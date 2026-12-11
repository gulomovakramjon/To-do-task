package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AiTaskPriorityResult(
    val taskId: String,
    val priority: TaskPriority,
    val aiScore: Int,
    val reason: String,
    val suggestedLeadMinutes: Int
)

data class AiWeeklyReportResult(
    val productivityScore: Int,
    val headline: String,
    val summary: String,
    val strengths: List<String>,
    val recommendations: List<String>,
    val nextWeekFocus: String
)

class CadenceAiService {

    private val priorityBatchSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                description = "Ranked list of prioritization decisions for each active task",
                items = Schema.obj(
                    properties = mapOf(
                        "taskId" to Schema.string(description = "Exact ID of the task from input"),
                        "priority" to Schema.enumeration(
                            values = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW"),
                            description = "Recommended priority level"
                        ),
                        "aiScore" to Schema.integer(description = "Urgency and impact score from 1 to 100"),
                        "reason" to Schema.string(description = "Concise one-sentence rationale (under 140 chars)"),
                        "suggestedLeadMinutes" to Schema.integer(
                            description = "Smart deadline reminder lead time in minutes (15 to 480)"
                        )
                    )
                )
            )
        )
    )

    private val singleTaskSchema = Schema.obj(
        properties = mapOf(
            "priority" to Schema.enumeration(
                values = listOf("CRITICAL", "HIGH", "MEDIUM", "LOW"),
                description = "Recommended priority level"
            ),
            "aiScore" to Schema.integer(description = "Urgency and impact score from 1 to 100"),
            "reason" to Schema.string(description = "Concise one-sentence rationale (under 140 chars)"),
            "suggestedLeadMinutes" to Schema.integer(
                description = "Smart deadline reminder lead time in minutes (15 to 480)"
            )
        )
    )

    private val weeklyReportSchema = Schema.obj(
        properties = mapOf(
            "productivityScore" to Schema.integer(description = "Weekly productivity score from 0 to 100"),
            "headline" to Schema.string(description = "Short punchy editorial headline under 90 characters"),
            "summary" to Schema.string(description = "2 to 3 sentence executive summary of the week's progress"),
            "strengths" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 concrete strengths observed from completed tasks"
            ),
            "recommendations" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 specific actionable improvements for next week"
            ),
            "nextWeekFocus" to Schema.string(description = "One clear strategic focus theme for next week")
        )
    )

    private val systemPrompt = content {
        text(
            "You are Cadence, an expert productivity strategist and executive task coach. " +
                "Evaluate task urgency, deadline proximity, estimated effort, and life balance. " +
                "Be concise, practical, and accurate. Always return strictly valid JSON matching the requested schema."
        )
    }

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema,
        maxTokens: Int
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = systemPrompt,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = maxTokens
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryBatchModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, priorityBatchSchema, 6144)
    }

    private val fallbackBatchModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, priorityBatchSchema, 6144)
    }

    private val primarySingleModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, singleTaskSchema, 2048)
    }

    private val fallbackSingleModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, singleTaskSchema, 2048)
    }

    private val primaryReportModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, weeklyReportSchema, 4096)
    }

    private val fallbackReportModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, weeklyReportSchema, 4096)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun streamJsonWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        prompt: String
    ): String {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) {
                val buffer = StringBuilder()
                primary.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary AI model timed out; falling back to secondary model", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary AI model hit transient failure; falling back", e)
        }

        return withTimeout(FALLBACK_TIMEOUT_MS) {
            val buffer = StringBuilder()
            fallback.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }
    }

    suspend fun prioritizeTasks(
        activeTasks: List<TaskItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<AiTaskPriorityResult> {
        if (activeTasks.isEmpty()) return emptyList()
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val nowStr = fmt.format(Date(nowMillis))

        val taskLines = activeTasks.take(30).joinToString("\n") { task ->
            val dueText = if (task.dueAtMillis > 0L) {
                val diffHours = (task.dueAtMillis - nowMillis) / 3_600_000.0
                "${fmt.format(Date(task.dueAtMillis))} (in ${String.format(Locale.US, "%.1f", diffHours)}h)"
            } else {
                "No deadline"
            }
            "- id=${task.id} | title=${task.title} | category=${task.category} | currentPriority=${task.priority} | estMin=${task.estimatedMinutes} | due=$dueText | notes=${task.notes.take(120)}"
        }

        val prompt = """
            Current local time: $nowStr
            Prioritize every active task below by urgency, deadline proximity, effort, and impact.
            Overdue tasks or tasks due within 6 hours should usually score 85-100 (CRITICAL or HIGH).
            Tasks requiring longer effort with close deadlines deserve earlier suggestedLeadMinutes (e.g. 60-240).
            Return one item for every taskId provided.

            Tasks:
            $taskLines
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryBatchModel, fallbackBatchModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("AI prioritization returned an empty response.")

        val root = JSONObject(rawJson)
        val arr = root.getJSONArray("items")
        val results = mutableListOf<AiTaskPriorityResult>()
        val validIds = activeTasks.map { it.id }.toSet()

        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val taskId = obj.optString("taskId", "")
            if (taskId !in validIds) continue
            results += AiTaskPriorityResult(
                taskId = taskId,
                priority = TaskPriority.fromRaw(obj.optString("priority")),
                aiScore = obj.optInt("aiScore", 50).coerceIn(1, 100),
                reason = obj.optString("reason", "Prioritized by deadline and effort.").take(240),
                suggestedLeadMinutes = obj.optInt("suggestedLeadMinutes", 60).coerceIn(15, 480)
            )
        }
        return results
    }

    suspend fun analyzeSingleTask(
        title: String,
        notes: String,
        category: TaskCategory,
        dueAtMillis: Long,
        estimatedMinutes: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): AiTaskPriorityResult {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        val dueDesc = if (dueAtMillis > 0L) {
            val diffHours = (dueAtMillis - nowMillis) / 3_600_000.0
            "${fmt.format(Date(dueAtMillis))} (${String.format(Locale.US, "%.1f", diffHours)} hours from now)"
        } else {
            "No deadline set"
        }

        val prompt = """
            Evaluate this single task and suggest optimal priority, urgency score (1-100), brief reason, and smart notification lead minutes:
            Title: $title
            Notes: ${notes.ifBlank { "None" }}
            Category: ${category.name}
            Deadline: $dueDesc
            Estimated effort: $estimatedMinutes minutes
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primarySingleModel, fallbackSingleModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("AI task suggestion returned an empty response.")

        val obj = JSONObject(rawJson)
        return AiTaskPriorityResult(
            taskId = "",
            priority = TaskPriority.fromRaw(obj.optString("priority")),
            aiScore = obj.optInt("aiScore", 60).coerceIn(1, 100),
            reason = obj.optString("reason", "Balanced urgency and effort.").take(240),
            suggestedLeadMinutes = obj.optInt("suggestedLeadMinutes", 60).coerceIn(15, 480)
        )
    }

    suspend fun generateWeeklyProductivityReport(
        tasks: List<TaskItem>,
        weekLabel: String,
        metrics: WeeklyMetrics,
        nowMillis: Long = System.currentTimeMillis()
    ): AiWeeklyReportResult {
        val completedSample = tasks.filter { it.completed }.take(15).joinToString("\n") {
            "- [DONE] ${it.title} (${it.category}, ${it.priority}, ${it.estimatedMinutes}m)"
        }
        val openSample = tasks.filter { !it.completed }.sortedByDescending { it.aiScore }.take(15).joinToString("\n") {
            val overdueTag = if (it.dueAtMillis in 1 until nowMillis) "OVERDUE " else ""
            "- [${overdueTag}OPEN] ${it.title} (${it.category}, ${it.priority}, AI:${it.aiScore}, ${it.estimatedMinutes}m)"
        }

        val prompt = """
            Generate a personalized Weekly Productivity Report for week: $weekLabel.

            Metrics:
            - Total tracked tasks: ${metrics.totalTasks}
            - Completed tasks: ${metrics.completedTasks} (${metrics.completionRatePercent}%)
            - Urgent/High tasks completed on time: ${metrics.urgentOnTimeCount}
            - Overdue open tasks: ${metrics.overdueCount}
            - Focus minutes completed: ${metrics.completedMinutes} min
            - Daily completion counts (Mon-Sun): ${metrics.dailyCompletions.joinToString { "${it.dayLabel}:${it.count}" }}
            - Category breakdown: ${metrics.categoryTotals.entries.joinToString { "${it.key.label}:${it.value}" }}

            Completed Tasks:
            ${completedSample.ifBlank { "None yet" }}

            Remaining Open Tasks:
            ${openSample.ifBlank { "None" }}

            Give honest, encouraging, concrete coaching grounded in the actual numbers and tasks above.
        """.trimIndent()

        val rawJson = streamJsonWithFallback(primaryReportModel, fallbackReportModel, prompt)
        if (rawJson.isBlank()) throw IllegalStateException("AI weekly report returned an empty response.")

        val obj = JSONObject(rawJson)
        val strengthsArr = obj.optJSONArray("strengths")
        val recsArr = obj.optJSONArray("recommendations")
        val strengths = buildList {
            if (strengthsArr != null) {
                for (i in 0 until strengthsArr.length()) {
                    val s = strengthsArr.optString(i, "").trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }
        val recommendations = buildList {
            if (recsArr != null) {
                for (i in 0 until recsArr.length()) {
                    val s = recsArr.optString(i, "").trim()
                    if (s.isNotEmpty()) add(s)
                }
            }
        }

        return AiWeeklyReportResult(
            productivityScore = obj.optInt("productivityScore", metrics.completionRatePercent).coerceIn(0, 100),
            headline = obj.optString("headline", "Weekly Productivity Snapshot").take(160),
            summary = obj.optString("summary", "Here is a summary of your task momentum this week.").take(1000),
            strengths = strengths.take(6),
            recommendations = recommendations.take(6),
            nextWeekFocus = obj.optString("nextWeekFocus", "Prioritize high-impact work early each day.").take(300)
        )
    }

    companion object {
        private const val TAG = "CadenceAiService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
