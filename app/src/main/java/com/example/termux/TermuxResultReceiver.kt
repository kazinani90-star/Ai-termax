package com.example.termux

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class TermuxResultEvent(
    val executionId: Long,
    val projectId: String,
    val stdout: String,
    val stderr: String,
    val exitCode: Int,
    val errorCode: Int,
    val errorMessage: String
)

object TermuxExecutionBus {
    private val _results = MutableSharedFlow<TermuxResultEvent>(extraBufferCapacity = 32)
    val results: SharedFlow<TermuxResultEvent> = _results.asSharedFlow()

    fun emit(event: TermuxResultEvent) {
        _results.tryEmit(event)
    }
}

class TermuxResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val executionId = intent.getLongExtra(EXTRA_EXECUTION_ID, -1L)
        val projectId = intent.getStringExtra(EXTRA_PROJECT_ID).orEmpty()

        val resultBundle = intent.getBundleExtra("result")
        val stdout = resultBundle?.getString("stdout")
            ?: intent.getStringExtra("stdout")
            ?: ""
        val stderr = resultBundle?.getString("stderr")
            ?: intent.getStringExtra("stderr")
            ?: ""
        val exitCode = resultBundle?.getInt("exitCode", 0)
            ?: intent.getIntExtra("exitCode", 0)
        val errCode = resultBundle?.getInt("err", 0)
            ?: intent.getIntExtra("err", 0)
        val errMsg = resultBundle?.getString("errmsg")
            ?: intent.getStringExtra("errmsg")
            ?: ""

        TermuxExecutionBus.emit(
            TermuxResultEvent(
                executionId = executionId,
                projectId = projectId,
                stdout = stdout,
                stderr = stderr,
                exitCode = exitCode,
                errorCode = errCode,
                errorMessage = errMsg
            )
        )
    }

    companion object {
        const val EXTRA_EXECUTION_ID = "extra_execution_id"
        const val EXTRA_PROJECT_ID = "extra_project_id"
    }
}
