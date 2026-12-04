package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.BrandLogoMark
import com.example.ui.components.LanguageSelectorPill
import com.example.ui.theme.AppTheme
import com.example.ui.theme.AppThemeMode

@Composable
fun AuthScreen(
    isBusy: Boolean,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onSignIn: (email: String, password: String) -> Unit,
    onSignUp: (email: String, password: String, fullName: String, phone: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var isSignUpMode by remember { mutableStateOf(false) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(c.background, c.authGradientMid, c.background)
                )
            )
            .safeDrawingPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                LanguageSelectorPill(currentLanguage = currentLanguage, onSelect = onLanguageChange)
            }

            Spacer(Modifier.height(20.dp))

            BrandLogoMark(
                size = 112.dp,
                cornerRadius = 24.dp,
                modifier = Modifier.testTag("auth_brand_logo")
            )

            Spacer(Modifier.height(16.dp))

            Text(
                text = strings.appName,
                style = MaterialTheme.typography.headlineMedium,
                color = c.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = strings.tagline,
                style = MaterialTheme.typography.bodyMedium,
                color = c.textSecondary
            )

            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = c.surface,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isSignUpMode,
                            onClick = { isSignUpMode = false; validationError = null },
                            shape = SegmentedButtonDefaults.itemShape(0, 2)
                        ) {
                            Text(strings.signIn)
                        }
                        SegmentedButton(
                            selected = isSignUpMode,
                            onClick = { isSignUpMode = true; validationError = null },
                            shape = SegmentedButtonDefaults.itemShape(1, 2)
                        ) {
                            Text(strings.createAccount)
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    val inputColors = if (c.mode == AppThemeMode.BLACK_AND_WHITE) {
                        OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = c.surface,
                            unfocusedContainerColor = c.surface,
                            focusedBorderColor = c.strongBorder,
                            unfocusedBorderColor = c.textMuted,
                            focusedTextColor = c.textPrimary,
                            unfocusedTextColor = c.textPrimary
                        )
                    } else {
                        OutlinedTextFieldDefaults.colors()
                    }

                    if (isSignUpMode) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(strings.fullName) },
                            leadingIcon = { Icon(Icons.Filled.Person, contentDescription = strings.fullName) },
                            singleLine = true,
                            colors = inputColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_name_input")
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(strings.phoneNumber) },
                            leadingIcon = { Icon(Icons.Filled.Phone, contentDescription = strings.phoneNumber) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            colors = inputColors,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("signup_phone_input")
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(strings.email) },
                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = strings.email) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        colors = inputColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_email_input")
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.password) },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = strings.password) },
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = strings.password
                                )
                            }
                        },
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        colors = inputColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("auth_password_input")
                    )

                    if (validationError != null) {
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = validationError!!,
                            color = c.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val cleanEmail = email.trim()
                            if (!cleanEmail.contains("@") || password.length < 6) {
                                validationError = strings.authErrorInvalid
                                return@Button
                            }
                            if (isSignUpMode && fullName.trim().length < 2) {
                                validationError = strings.authErrorInvalid
                                return@Button
                            }
                            validationError = null
                            if (isSignUpMode) {
                                onSignUp(cleanEmail, password, fullName, phone)
                            } else {
                                onSignIn(cleanEmail, password)
                            }
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("auth_submit_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = c.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = if (isSignUpMode) strings.signUp else strings.signIn,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GymSetupScreen(
    isBusy: Boolean,
    currentLanguage: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onSubmitGym: (name: String, phone: String, city: String) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var gymName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(c.background)
            .safeDrawingPadding()
            .padding(20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .align(Alignment.Center)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onSignOut) { Text(strings.signOut) }
                LanguageSelectorPill(currentLanguage = currentLanguage, onSelect = onLanguageChange)
            }

            Spacer(Modifier.height(20.dp))
            BrandLogoMark(
                size = 88.dp,
                cornerRadius = 20.dp,
                modifier = Modifier.testTag("setup_brand_logo")
            )
            Spacer(Modifier.height(12.dp))
            Text(strings.setupYourGym, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary)
            Spacer(Modifier.height(6.dp))
            Text(strings.setupGymSubtitle, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            Spacer(Modifier.height(24.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = c.surface,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    OutlinedTextField(
                        value = gymName,
                        onValueChange = { gymName = it },
                        label = { Text(strings.gymName) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_gym_name_input")
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(strings.phoneNumber) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text(strings.city) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (errorText != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(errorText!!, color = c.error, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            if (gymName.trim().length < 2) {
                                errorText = strings.authErrorInvalid
                                return@Button
                            }
                            errorText = null
                            onSubmitGym(gymName, phone, city)
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("setup_gym_submit_button")
                    ) {
                        if (isBusy) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        else Text(strings.continueToDashboard)
                    }
                }
            }
        }
    }
}
