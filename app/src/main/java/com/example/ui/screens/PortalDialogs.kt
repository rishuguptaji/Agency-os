package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firestore.ClientDoc
import com.example.data.firestore.InvoiceDoc
import com.example.data.firestore.todayIsoDateIst

@Composable
internal fun EditContactDialog(
    client: ClientDoc,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var phone by remember { mutableStateOf(client.phone) }
    var address by remember { mutableStateOf(client.address) }
    var state by remember { mutableStateOf(client.state) }
    var gstin by remember { mutableStateOf(client.gstin) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.portal_profile_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(phone, { phone = it }, label = { Text(stringResource(R.string.crm_field_phone)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(address, { address = it }, label = { Text(stringResource(R.string.crm_field_address)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(state, { state = it }, label = { Text(stringResource(R.string.crm_field_state)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(gstin, { gstin = it }, label = { Text(stringResource(R.string.crm_field_gstin)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(phone, address, state, gstin) }) { Text(stringResource(R.string.portal_profile_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
internal fun AddHttpsFileDialog(
    title: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    val defaultCategory = stringResource(R.string.portal_upload_default_category)
    var docTitle by remember { mutableStateOf("") }
    var category by remember(defaultCategory) { mutableStateOf(defaultCategory) }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(docTitle, { docTitle = it }, label = { Text(stringResource(R.string.crm_docs_title_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(category, { category = it }, label = { Text(stringResource(R.string.crm_docs_category_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.crm_docs_url_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(docTitle, category, url) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
internal fun AddRequirementDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var reqTitle by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("medium") }
    var url by remember { mutableStateOf("") }
    val priorityOptions = listOf(
        "low" to R.string.portal_priority_low,
        "medium" to R.string.portal_priority_medium,
        "high" to R.string.portal_priority_high,
        "urgent" to R.string.portal_priority_urgent
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.portal_requirement_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(reqTitle, { reqTitle = it }, label = { Text(stringResource(R.string.portal_requirement_title_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(details, { details = it }, label = { Text(stringResource(R.string.portal_requirement_details_label)) }, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(priorityOptions) { (wire, labelRes) ->
                        FilterChip(
                            selected = priority == wire,
                            onClick = { priority = wire },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                OutlinedTextField(url, { url = it }, label = { Text(stringResource(R.string.msg_attach_url_label)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(reqTitle, details, priority, url) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
internal fun RevisionDialog(
    deliverableTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var comment by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_request_revision)}: $deliverableTitle") },
        text = {
            OutlinedTextField(comment, { comment = it }, label = { Text(stringResource(R.string.portal_revision_comment_label)) }, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { Button(onClick = { onConfirm(comment) }) { Text(stringResource(R.string.crm_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
internal fun CreateInvoiceDialog(
    client: ClientDoc,
    onDismiss: () -> Unit,
    onCreate: (String, String, String, String, String, String, String) -> Unit
) {
    var status by remember { mutableStateOf("sent") }
    var subtotal by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("0") }
    var issueDate by remember { mutableStateOf(todayIsoDateIst()) }
    var dueDate by remember { mutableStateOf(todayIsoDateIst()) }
    var notes by remember { mutableStateOf("") }
    var pdfUrl by remember { mutableStateOf("") }
    val statusOptions = listOf(
        "sent" to R.string.portal_inv_status_sent,
        "draft" to R.string.portal_inv_status_draft
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_invoice_new)} · ${client.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(statusOptions) { (wire, labelRes) ->
                        FilterChip(
                            selected = status == wire,
                            onClick = { status = wire },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                OutlinedTextField(subtotal, { subtotal = it }, label = { Text(stringResource(R.string.portal_invoice_subtotal)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tax, { tax = it }, label = { Text(stringResource(R.string.portal_invoice_tax)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(issueDate, { issueDate = it }, label = { Text(stringResource(R.string.portal_invoice_issue_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(dueDate, { dueDate = it }, label = { Text(stringResource(R.string.portal_invoice_due_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pdfUrl, { pdfUrl = it }, label = { Text(stringResource(R.string.portal_invoice_pdf_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text(stringResource(R.string.crm_field_notes)) }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onCreate(status, subtotal, tax, issueDate, dueDate, notes, pdfUrl) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}

@Composable
internal fun RecordPaymentDialog(
    invoice: InvoiceDoc,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    val balanceRupees = ((invoice.totalPaise - invoice.paidPaise).coerceAtLeast(0L) / 100L).toString()
    var amount by remember { mutableStateOf(balanceRupees) }
    var method by remember { mutableStateOf("bank_transfer") }
    var reference by remember { mutableStateOf("") }
    var receiptUrl by remember { mutableStateOf("") }
    val methods = listOf(
        "bank_transfer" to R.string.portal_pay_method_bank,
        "upi" to R.string.portal_pay_method_upi,
        "card" to R.string.portal_pay_method_card,
        "cash" to R.string.portal_pay_method_cash
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${stringResource(R.string.portal_record_payment)} · ${invoice.invoiceNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, label = { Text(stringResource(R.string.portal_payment_amount)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(methods) { (wire, labelRes) ->
                        FilterChip(
                            selected = method == wire,
                            onClick = { method = wire },
                            label = { Text(stringResource(labelRes)) }
                        )
                    }
                }
                OutlinedTextField(reference, { reference = it }, label = { Text(stringResource(R.string.portal_payment_reference)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(receiptUrl, { receiptUrl = it }, label = { Text(stringResource(R.string.portal_payment_receipt_url)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { Button(onClick = { onSave(amount, method, reference, receiptUrl) }) { Text(stringResource(R.string.crm_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.crm_cancel)) } }
    )
}
