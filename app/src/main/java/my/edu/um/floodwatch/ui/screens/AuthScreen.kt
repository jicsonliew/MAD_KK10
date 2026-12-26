package my.edu.um.floodwatch.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import my.edu.um.floodwatch.data.local.UmSeedData
import my.edu.um.floodwatch.domain.model.CommuteMode
import my.edu.um.floodwatch.ui.components.icon
import my.edu.um.floodwatch.ui.theme.UmGoldAccent
import my.edu.um.floodwatch.ui.theme.UmNavyDark
import my.edu.um.floodwatch.ui.theme.UmNavyPrimary
import my.edu.um.floodwatch.ui.theme.UnsafeRedBg
import my.edu.um.floodwatch.ui.theme.UnsafeRedBorder
import my.edu.um.floodwatch.ui.theme.UnsafeRedText

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    selectedCommuteMode: CommuteMode,
    registeredAccountsCount: Int,
    isAuthSubmitting: Boolean,
    errorMessage: String?,
    statusMessage: String?,
    onSelectCommuteMode: (CommuteMode) -> Unit,
    onLoginUmCredentials: (email: String, password: String) -> Unit,
    onRegisterUmAccount: (
        email: String,
        password: String,
        confirmPassword: String,
        displayName: String,
        matricOrStaffId: String,
        facultyOrCollege: String
    ) -> Unit,
    onResendVerification: (email: String, password: String) -> Unit,
    onForgotPassword: (email: String) -> Unit,
    onContinueAsGuest: () -> Unit,
    onClearError: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Sign In, 1 = Register
    var email by rememberSaveable { mutableStateOf(UmSeedData.DEMO_SISWA_EMAIL) }
    var password by rememberSaveable { mutableStateOf(UmSeedData.DEMO_SISWA_PASSWORD) }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var displayName by rememberSaveable { mutableStateOf("") }
    var matricOrStaffId by rememberSaveable { mutableStateOf("") }
    var facultyOrCollege by rememberSaveable { mutableStateOf("FSKTM • KK10") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
    ) {
        // UM Emergency Branding Header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(UmNavyDark, UmNavyPrimary)
                    )
                )
                .padding(horizontal = 20.dp, vertical = 26.dp)
        ) {
            Column {
                Surface(
                    color = Color(0x26F4B400),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, UmGoldAccent)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Public,
                            contentDescription = null,
                            tint = UmGoldAccent,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "UNIVERSITI MALAYA • SDG 13 CLIMATE ACTION",
                            style = MaterialTheme.typography.labelSmall,
                            color = UmGoldAccent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = UmGoldAccent,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "UM FloodWatch",
                            style = MaterialTheme.typography.headlineMedium,
                            color = Color.White
                        )
                        Text(
                            text = "Firebase Email/Password • Verified UM accounts • $registeredAccountsCount local demo accounts",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            // UM Siswa / Staff Cryptographic Sign In & Registration Card (FR1.1)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    PrimaryTabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = {
                                selectedTab = 0
                                onClearError()
                            },
                            text = { Text("UM Sign In") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = {
                                selectedTab = 1
                                if (email == UmSeedData.DEMO_SISWA_EMAIL || email == UmSeedData.DEMO_STAFF_EMAIL) {
                                    email = ""
                                    password = ""
                                    confirmPassword = ""
                                }
                                onClearError()
                            },
                            text = { Text("Register UM ID") }
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    if (selectedTab == 0) {
                        // Quick Demo Credential Fillers for Live Presentation
                        Text(
                            text = "LOCAL DEMO ACCOUNTS (TAP TO FILL):",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    email = UmSeedData.DEMO_SISWA_EMAIL
                                    password = UmSeedData.DEMO_SISWA_PASSWORD
                                    onClearError()
                                },
                                leadingIcon = {
                                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text("Siswa: Aiman (KK10)") }
                            )
                            AssistChip(
                                onClick = {
                                    email = UmSeedData.DEMO_STAFF_EMAIL
                                    password = UmSeedData.DEMO_STAFF_PASSWORD
                                    onClearError()
                                },
                                leadingIcon = {
                                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text("Staff: Dr. Farah (Eng)") }
                            )
                        }
                        Text(
                            text = "Demo accounts stay on this device and are read-only. Use your own UM email to access Firebase.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    } else {
                        OutlinedTextField(
                            value = displayName,
                            onValueChange = {
                                displayName = it
                                onClearError()
                            },
                            label = { Text("Full Name (Siswa / Staff)") },
                            placeholder = { Text("e.g. Muhammad Danish") },
                            leadingIcon = { Icon(Icons.Filled.Badge, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = matricOrStaffId,
                                onValueChange = {
                                    matricOrStaffId = it
                                    onClearError()
                                },
                                label = { Text("Matric / Staff ID") },
                                placeholder = { Text("U22004819") },
                                leadingIcon = { Icon(Icons.Filled.Numbers, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(0.95f)
                            )
                            OutlinedTextField(
                                value = facultyOrCollege,
                                onValueChange = {
                                    facultyOrCollege = it
                                    onClearError()
                                },
                                label = { Text("Faculty / KK") },
                                placeholder = { Text("FSKTM / KK10") },
                                leadingIcon = { Icon(Icons.Filled.AccountBalance, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(1.15f)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }

                    OutlinedTextField(
                        value = email,
                        onValueChange = {
                            email = it
                            onClearError()
                        },
                        label = { Text("UM Official Email") },
                        placeholder = { Text("username@siswa.um.edu.my") },
                        leadingIcon = { Icon(Icons.Filled.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AssistChip(
                            onClick = {
                                val prefix = email.substringBefore("@").ifBlank { "siswa2007" }
                                email = "$prefix@siswa.um.edu.my"
                                onClearError()
                            },
                            label = { Text("+ @siswa.um.edu.my") }
                        )
                        AssistChip(
                            onClick = {
                                val prefix = email.substringBefore("@").ifBlank { "staff.fsktm" }
                                email = "$prefix@um.edu.my"
                                onClearError()
                            },
                            label = { Text("+ @um.edu.my (Staff)") }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = password,
                        onValueChange = {
                            password = it
                            onClearError()
                        },
                        label = {
                            Text(
                                if (selectedTab == 0) "UM Account Password" else "Create Password (min 8 chars, letter + digit)"
                            )
                        },
                        leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = "Toggle password visibility"
                                )
                            }
                        },
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedTab == 1) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it
                                onClearError()
                            },
                            label = { Text("Confirm Password") },
                            leadingIcon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                            visualTransformation = if (passwordVisible) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (selectedTab == 0) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TextButton(
                                onClick = { onForgotPassword(email) },
                                enabled = !isAuthSubmitting
                            ) { Text("Forgot password?") }
                            TextButton(
                                onClick = { onResendVerification(email, password) },
                                enabled = !isAuthSubmitting
                            ) { Text("Resend verification") }
                        }
                    }

                    if (!errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = UnsafeRedBg,
                            border = BorderStroke(1.dp, UnsafeRedBorder),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = UnsafeRedText,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = {
                            if (selectedTab == 0) {
                                onLoginUmCredentials(email, password)
                            } else {
                                onRegisterUmAccount(
                                    email,
                                    password,
                                    confirmPassword,
                                    displayName,
                                    matricOrStaffId,
                                    facultyOrCollege
                                )
                            }
                        },
                        enabled = !isAuthSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = UmNavyPrimary,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (isAuthSubmitting) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (selectedTab == 0) {
                                "Sign in with UM Firebase account"
                            } else {
                                "Create account and send verification email"
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    if (!statusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // One-Tap Guest Visitor Card (FR1.1)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                border = BorderStroke(1.5.dp, UmGoldAccent),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Instant Emergency Guest Access",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = UmNavyDark
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Visiting UM or caught in heavy rain? Enter with a local read-only guest session, campus map & emergency dialers.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onContinueAsGuest,
                        border = BorderStroke(1.5.dp, UmNavyPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonOutline,
                            contentDescription = null,
                            tint = UmNavyPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "One-Tap Guest Visitor Mode",
                            style = MaterialTheme.typography.labelLarge,
                            color = UmNavyPrimary
                        )
                    }
                }
            }

            // FR1.2 Quick Commute Mode Pre-Selection
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Default Campus Commute Mode",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Registered UM accounts restore their saved commute mode automatically upon sign-in.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    CommuteMode.entries.forEach { mode ->
                        val selected = mode == selectedCommuteMode
                        Surface(
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
                            ),
                            shape = RoundedCornerShape(10.dp),
                            onClick = { onSelectCommuteMode(mode) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                Icon(
                                    imageVector = mode.icon(),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = mode.thresholdNote,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
