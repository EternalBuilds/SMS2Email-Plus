package io.github.sms2email.sms2email.ui

import androidx.compose.runtime.saveable.Saver
import io.github.sms2email.sms2email.backup.decodeCondition
import io.github.sms2email.sms2email.backup.decodeForward
import io.github.sms2email.sms2email.backup.decodeRule
import io.github.sms2email.sms2email.backup.encodeCondition
import io.github.sms2email.sms2email.backup.encodeForward
import io.github.sms2email.sms2email.backup.encodeRule
import io.github.sms2email.sms2email.preferences.EmailPreference
import io.github.sms2email.sms2email.preferences.FilterRule
import io.github.sms2email.sms2email.preferences.TextCondition

// Savers for rememberSaveable, so typed input survives the screen being recreated (rotation,
// or Android reclaiming the app in the background). Values are stored as strings.

internal val ForwardSaver = Saver<EmailPreference, String>(save = { encodeForward(it) }, restore = { decodeForward(it) })

internal val RuleSaver = Saver<FilterRule, String>(save = { encodeRule(it) }, restore = { decodeRule(it) })

/** A condition that may be off (null). */
internal val OptionalConditionSaver =
    Saver<TextCondition?, String>(
        save = { it?.let(::encodeCondition) ?: "" },
        restore = { if (it.isEmpty()) null else decodeCondition(it) },
    )

/** SIM slots that may be off (null). */
internal val OptionalSlotsSaver =
    Saver<List<Int>?, String>(
        save = { it?.joinToString(",", prefix = "[", postfix = "]") ?: "" },
        restore = { text ->
          if (text.isEmpty()) null
          else text.removeSurrounding("[", "]").split(',').filter { it.isNotBlank() }.map { it.trim().toInt() }
        },
    )

internal val StringListSaver =
    Saver<List<String>, String>(save = { it.joinToString("\n") }, restore = { t -> t.split('\n').filter { it.isNotEmpty() } })
