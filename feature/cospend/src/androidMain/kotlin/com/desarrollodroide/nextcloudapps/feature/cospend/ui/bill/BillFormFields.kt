package com.desarrollodroide.nextcloudapps.feature.cospend.ui.bill

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.desarrollodroide.nextcloudapps.cospend.R
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.cleanAmountInput
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.currencyGoesFirst
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.dayOf
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.dayText
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.decimalSeparator
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.movedTo
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.common.text
import com.desarrollodroide.nextcloudapps.feature.cospend.ui.models.BillFormUiState
import com.desarrollodroide.nextcloudapps.model.cospend.CospendBillDraft
import com.desarrollodroide.nextcloudapps.model.cospend.CospendProject
import com.desarrollodroide.nextcloudapps.model.cospend.amountInput
import com.desarrollodroide.nextcloudapps.model.cospend.parseAmount
import com.desarrollodroide.nextcloudapps.ui.R as UiR
import java.time.LocalDate

/** What the expense says, and how much it was. */
@Composable
internal fun Fields(form: BillFormUiState, project: CospendProject, actions: BillFormActions) {
    val draft = form.draft
    val focus = LocalFocusManager.current
    AmountField(form, project.currency) { amount -> actions.onEdit { it.copy(amount = amount) } }
    OutlinedTextField(
        value = draft.what,
        onValueChange = { text -> actions.onEdit { it.copy(what = text) } },
        label = { Text(stringResource(R.string.cospend_what_was_it)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().testTag("co_what")
    )
    var isCommentOpen by rememberSaveable { mutableStateOf(draft.comment.isNotEmpty()) }
    Choices(draft, project, actions, isCommentOpen) { isCommentOpen = true }
    if (isCommentOpen) {
        OutlinedTextField(
            value = draft.comment,
            onValueChange = { text -> actions.onEdit { it.copy(comment = text) } },
            label = { Text(stringResource(R.string.cospend_comment)) },
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("co_comment")
        )
    }
}

/** The amount, as big as it matters. */
@Composable
private fun AmountField(form: BillFormUiState, currency: String, onChange: (Double?) -> Unit) {
    // What is written, which is not always a number: "12." is on its way to be one.
    var written by rememberSaveable(form.original.id, stateSaver = TextFieldValue.Saver) {
        val text = amountInput(form.draft.amount, decimalSeparator())
        mutableStateOf(TextFieldValue(text, TextRange(text.length)))
    }
    val requester = remember { FocusRequester() }
    var hasAsked by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Only for a new one, and only once: looking at one that is there does not need the keyboard.
        if (form.isNew && !hasAsked) requester.requestFocus()
        hasAsked = true
    }
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.cospend_amount)
    val goesFirst = currencyGoesFirst()
    val style = MaterialTheme.typography.displayLarge.copy(
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onBackground
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
    ) {
        if (goesFirst) Currency(currency)
        BasicTextField(
            value = written,
            onValueChange = { value ->
                val before = written.text
                written = cleanAmountInput(value)
                if (written.text != before) onChange(parseAmount(written.text))
            },
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Down) }),
            modifier = Modifier
                .width(IntrinsicSize.Min)
                .widthIn(min = 48.dp)
                .focusRequester(requester)
                .semantics { contentDescription = label }
                .testTag("co_amount"),
            decorationBox = { field ->
                Box {
                    if (written.text.isEmpty()) {
                        Text("0", style = style, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
                    }
                    field()
                }
            }
        )
        if (!goesFirst) Currency(currency)
    }
}

@Composable
private fun Currency(currency: String) {
    if (currency.isEmpty()) return
    Text(
        currency,
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** What an expense can go without, in one line. */
@Composable
private fun Choices(
    draft: CospendBillDraft,
    project: CospendProject,
    actions: BillFormActions,
    isCommentOpen: Boolean,
    onCommentClick: () -> Unit,
) {
    var open by rememberSaveable { mutableStateOf<Choice?>(null) }
    val category = project.category(draft.categoryId)
    val paymentMode = project.paymentMode(draft.paymentModeId)
    val day = draft.timestamp?.let(::dayOf) ?: LocalDate.now()
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
    ) {
        ChoiceChip(
            category?.text() ?: stringResource(R.string.cospend_category), category != null, category?.icon,
            Icons.Outlined.Category, "co_category"
        ) { open = Choice.CATEGORY }
        ChoiceChip(dayText(day), draft.timestamp != null, null, Icons.Outlined.CalendarMonth, "co_date") {
            open = Choice.DATE
        }
        if (project.paymentModes.isNotEmpty()) {
            ChoiceChip(
                paymentMode?.name ?: stringResource(R.string.cospend_payment), paymentMode != null, paymentMode?.icon,
                Icons.Outlined.CreditCard, "co_payment"
            ) { open = Choice.PAYMENT }
        }
        if (!isCommentOpen) {
            ChoiceChip(
                stringResource(R.string.cospend_comment), false, null, Icons.AutoMirrored.Outlined.Notes,
                "co_add_comment", onCommentClick
            )
        }
    }
    when (open) {
        Choice.CATEGORY -> LabelSheet(
            title = stringResource(R.string.cospend_category),
            none = stringResource(UiR.string.common_no_category),
            labels = project.categories,
            selectedId = draft.categoryId,
            onDismiss = { open = null }
        ) { id -> actions.onEdit { it.copy(categoryId = id) } }
        Choice.PAYMENT -> LabelSheet(
            title = stringResource(R.string.cospend_payment),
            none = stringResource(R.string.cospend_no_payment),
            labels = project.paymentModes,
            selectedId = draft.paymentModeId,
            onDismiss = { open = null }
        ) { id -> actions.onEdit { it.copy(paymentModeId = id) } }
        Choice.DATE -> DayDialog(day, onDismiss = { open = null }) { chosen ->
            val moment = draft.timestamp ?: (System.currentTimeMillis() / 1000)
            actions.onEdit { it.copy(timestamp = movedTo(moment, chosen)) }
        }
        null -> Unit
    }
}

private enum class Choice { CATEGORY, DATE, PAYMENT }

@Composable
private fun ChoiceChip(
    text: String,
    isSet: Boolean,
    emoji: String?,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
) = FilterChip(
    selected = isSet,
    onClick = onClick,
    label = { Text(text, maxLines = 1) },
    leadingIcon = {
        if (emoji.isNullOrBlank()) Icon(icon, contentDescription = null, Modifier.widthIn(max = 18.dp)) else Text(emoji)
    },
    shape = RoundedCornerShape(12.dp),
    modifier = Modifier.heightIn(min = 40.dp).testTag(testTag)
)
