package com.tracex.app.ui.components

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType

/**
 * KeyboardOptions configured for hostnames, domains, URLs and IPs.
 * Disables auto-correct and auto-capitalization and switches Samsung Keyboard / Gboard
 * into URI mode so typing a dot (".") never inserts an unwanted trailing space before the TLD.
 */
fun uriKeyboardOptions(imeAction: ImeAction = ImeAction.Done): KeyboardOptions = KeyboardOptions(
    capitalization = KeyboardCapitalization.None,
    autoCorrectEnabled = false,
    keyboardType = KeyboardType.Uri,
    imeAction = imeAction
)

/**
 * Strips any whitespace (including auto-spaces injected by mobile keyboards after ".")
 * while typing domains, hosts, URLs, IP addresses, or CIDR subnets.
 */
fun sanitizeHostInput(input: String): String = input.filterNot { it.isWhitespace() }
