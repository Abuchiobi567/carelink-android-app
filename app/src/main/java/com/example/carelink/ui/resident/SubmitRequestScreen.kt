package com.example.carelink.ui.resident

import androidx.compose.foundation.layout.PaddingValues
import com.example.carelink.ui.components.CareCard
import com.example.carelink.ui.components.DetailTopBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.carelink.data.models.ConcernCategory
import com.example.carelink.ui.components.RadioOption
import com.example.carelink.util.NotificationsHelper

@Composable
fun SubmitRequestScreen(
    viewModel: SubmitRequestViewModel,
    onSubmitted: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val editable = form.editable

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
    ) {
        DetailTopBar(title = if (form.isNew) "New request" else if (editable) "Draft request" else "Request", onBack = onBack)
        Text(
            text = if (editable) "Tell us who you're worried about and why. Save a draft any time, then submit."
            else "This request has been submitted and can no longer be edited.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = form.title,
            onValueChange = viewModel::setTitle,
            label = { Text("Title") },
            singleLine = true,
            enabled = editable,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = form.description,
            onValueChange = viewModel::setDescription,
            label = { Text("Describe your concern") },
            enabled = editable,
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Concern category",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Column {
            ConcernCategory.ALL.forEach { option ->
                RadioOption(
                    label = option,
                    selected = form.category == option,
                    onSelect = { viewModel.setCategory(option) },
                    enabled = editable
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = form.address,
            onValueChange = viewModel::setAddress,
            label = { Text("Resident's address") },
            enabled = editable,
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = form.notes,
            onValueChange = viewModel::setNotes,
            label = { Text("Additional notes (optional)") },
            enabled = editable,
            minLines = 2,
            modifier = Modifier.fillMaxWidth()
        )

        form.statusMessage?.let {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = it, color = Color(0xFF2E7D32), style = MaterialTheme.typography.bodyMedium)
        }
        form.errorMessage?.let {
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        Spacer(modifier = Modifier.height(20.dp))

        if (editable) {
            // primary actions: save draft / submit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = viewModel::save,
                    enabled = !form.busy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Save Draft")
                }
                Button(
                    onClick = {
                        viewModel.submit { title ->
                            NotificationsHelper.sendSubmissionConfirmation(context, title)
                            onSubmitted()
                        }
                    },
                    enabled = !form.busy,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Submit")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            TextButton(onClick = { viewModel.delete(onDeleted) }, enabled = !form.busy) {
                Text(if (form.isNew) "Discard" else "Delete draft", color = MaterialTheme.colorScheme.error)
            }
        }


        if (!form.loaded) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Loading...", style = MaterialTheme.typography.bodyMedium)
        }
    }
}
