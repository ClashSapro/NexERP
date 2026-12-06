package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.CompanyType
import com.example.model.CompanyValidationReport
import com.example.model.CompanyValidator
import com.example.model.VerificationStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.ErpCard
import com.example.ui.components.FilterChipRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoExecutive
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.RoseCritical

private enum class VerificationViewMode(val label: String) {
    VERIFY_COMPANY("Company Details"),
    STARTUP_ADVISOR("New Company Advice")
}

private data class StartupAdviceTrack(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val summary: String,
    val steps: List<String>
)

private val STARTUP_ADVICE_TRACKS = listOf(
    StartupAdviceTrack(
        id = "legal",
        title = "1. Legal Registration & Tax IDs",
        icon = Icons.Outlined.AccountBalance,
        summary = "Establish legitimacy with suppliers, banks, and payment gateways before scaling sales.",
        steps = listOf(
            "Choose a structure: Sole Proprietorship for solo retail, Partnership/LLP for co-founders, or Pvt Ltd for equity growth.",
            "Obtain a business PAN & dedicated Current Bank Account to keep personal and company cash flow separate.",
            "Apply for MSME / Udyam Registration (free online) for priority credit and lower collateral loans.",
            "Register for GSTIN once crossing turnover thresholds or selling interstate/online via your webstore."
        )
    ),
    StartupAdviceTrack(
        id = "pricing",
        title = "2. Catalog, Costing & Margins",
        icon = Icons.Outlined.Inventory2,
        summary = "Protect profitability by separating landed cost from retail pricing.",
        steps = listOf(
            "Include shipping, packaging, and taxes inside each product's Purchase Price so profit reports reflect real margins.",
            "Assign unique SKUs (e.g., NX-101) to every item—your website & mobile storefront will match stock using these SKUs.",
            "Set a realistic Reorder Level (typically 7–14 days of average sales) to receive automatic Low-Stock alerts."
        )
    ),
    StartupAdviceTrack(
        id = "billing",
        title = "3. Invoicing & Cash-Flow Discipline",
        icon = Icons.Outlined.ReceiptLong,
        summary = "Prevent receivable leaks and track every rupee/dollar from day one.",
        steps = listOf(
            "Configure clean Invoice (INV-) and Purchase Order (PO-) prefixes in Settings before issuing customer bills.",
            "Record partial or advance customer payments cleanly against Pending invoices rather than unrecorded notes.",
            "Log daily overheads (rent, utilities, delivery, staff salaries) in Expenses so Net Cash Profit stays accurate."
        )
    ),
    StartupAdviceTrack(
        id = "suppliers",
        title = "4. Supplier Credit & Procurement",
        icon = Icons.Outlined.LocalShipping,
        summary = "Optimize working capital by balancing stock availability and vendor payment terms.",
        steps = listOf(
            "Create Purchase Orders in Pending status when ordering, and mark Completed only after counting physical stock.",
            "Negotiate 15-to-30 day supplier credit windows once you establish repeat order history.",
            "Compare supplier landed rates periodically using the Purchases ledger before restocking high-volume items."
        )
    ),
    StartupAdviceTrack(
        id = "online",
        title = "5. Omnichannel Website & App Sync",
        icon = Icons.Outlined.Storefront,
        summary = "Sell both in-store and online without ever double-selling out-of-stock items.",
        steps = listOf(
            "Open More -> Online Store & Website Sync to connect your e-commerce website API or Direct Cloud Webhook.",
            "Enable Auto-Update Inventory & Billing so online checkouts immediately deduct stock and create invoices.",
            "Review any Failed Storefront Orders in the sync feed—NexERP flags shortages before negative inventory occurs."
        )
    )
)

@Composable
fun CompanyVerificationScreen(
    settings: BusinessSettings,
    isFirstTimeSetup: Boolean,
    initialAdvisorTab: Boolean = false,
    onSaveProfile: (BusinessSettings, String) -> Unit,
    onContinueAfterSetup: () -> Unit = {}
) {
    var mode by remember(initialAdvisorTab) {
        mutableStateOf(if (initialAdvisorTab) VerificationViewMode.STARTUP_ADVISOR else VerificationViewMode.VERIFY_COMPANY)
    }

    var businessName by remember(settings.businessName) {
        mutableStateOf(
            if (settings.businessName == "NexERP Retail & Wholesale" && !settings.companySetupCompleted) {
                ""
            } else {
                settings.businessName
            }
        )
    }
    var companyType by remember(settings.companyType) { mutableStateOf(settings.resolvedCompanyType) }
    var registrationNumber by remember(settings.registrationNumber) { mutableStateOf(settings.registrationNumber) }
    var taxId by remember(settings.taxId) { mutableStateOf(settings.taxId) }
    var phone by remember(settings.businessPhone) { mutableStateOf(settings.businessPhone) }
    var email by remember(settings.businessEmail) { mutableStateOf(settings.businessEmail) }
    var address by remember(settings.businessAddress) { mutableStateOf(settings.businessAddress) }
    var websiteUrl by remember(settings.websiteUrl) { mutableStateOf(settings.websiteUrl) }

    val liveReport: CompanyValidationReport = remember(businessName, registrationNumber, taxId, phone, email, address) {
        CompanyValidator.validate(
            businessName = businessName,
            registrationNumber = registrationNumber,
            taxId = taxId,
            phone = phone,
            email = email,
            address = address
        )
    }

    var showNewCompanyPrompt by remember { mutableStateOf(false) }
    val checklistState = remember { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("company_verification_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Executive Banner
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Brush.linearGradient(listOf(NavyMidnight, NavyDeep, IndigoExecutive)))
                    .padding(20.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                            Text(
                                text = if (isFirstTimeSetup) "Verify Your Company" else "Company Verification",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White
                            )
                        }
                        StatusPill(
                            text = if (liveReport.isValidCompany) "Valid (${liveReport.scorePercent}%)" else "${liveReport.scorePercent}% Ready",
                            tone = if (liveReport.isValidCompany) BadgeTone.SUCCESS else BadgeTone.WARNING
                        )
                    }
                    Text(
                        text = "Provide your official company and tax details so NexERP can verify business legitimacy for invoicing, compliance, and online store sync.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                    Spacer(Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { liveReport.scorePercent / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = if (liveReport.isValidCompany) EmeraldSuccess else AmberPending,
                        trackColor = Color.White.copy(alpha = 0.22f)
                    )
                }
            }
        }

        // Mode Switcher
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                VerificationViewMode.entries.forEach { tab ->
                    FilterChip(
                        selected = mode == tab,
                        onClick = { mode = tab },
                        label = { Text(tab.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (tab == VerificationViewMode.VERIFY_COMPANY) Icons.Outlined.Business else Icons.Outlined.Lightbulb,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("verify_tab_${tab.name.lowercase()}")
                    )
                }
            }
        }

        if (mode == VerificationViewMode.VERIFY_COMPANY) {
            // Live Validation Breakdown Card
            item {
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Verification Check Status", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    if (liveReport.isValidCompany) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EmeraldContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = EmeraldSuccess)
                                Text(
                                    "All required company & registration checks passed! Your business profile is valid.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = EmeraldSuccess
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AmberContainer.copy(alpha = 0.7f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AmberPending, modifier = Modifier.size(18.dp))
                                    Text(
                                        "Missing or unverified details (${liveReport.missingCriticalDetails.size + liveReport.formatWarnings.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = AmberPending
                                    )
                                }
                                liveReport.missingCriticalDetails.forEach { miss ->
                                    Text("• Missing: $miss", style = MaterialTheme.typography.bodySmall)
                                }
                                liveReport.formatWarnings.forEach { warn ->
                                    Text("• Check: $warn", style = MaterialTheme.typography.bodySmall, color = RoseCritical)
                                }
                            }
                        }
                    }
                }
            }

            // Company Form
            item {
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Official Company Details", style = MaterialTheme.typography.titleMedium)

                        OutlinedTextField(
                            value = businessName,
                            onValueChange = { businessName = it },
                            label = { Text("Legal / Company Name *") },
                            placeholder = { Text("e.g., Kaveri Retail Pvt Ltd") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("verify_business_name")
                        )

                        Text("Business Model", style = MaterialTheme.typography.labelLarge)
                        FilterChipRow(
                            options = CompanyType.entries.map { it to it.label },
                            selected = companyType,
                            onSelect = { companyType = it }
                        )

                        OutlinedTextField(
                            value = registrationNumber,
                            onValueChange = { registrationNumber = it.uppercase() },
                            label = { Text("Registration / GSTIN / CIN / EIN *") },
                            placeholder = { Text("e.g., 29AABCU9603R1ZM or UDYAM-KA-01-0012345") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("verify_reg_number")
                        )

                        OutlinedTextField(
                            value = taxId,
                            onValueChange = { taxId = it.uppercase() },
                            label = { Text("Tax / PAN / VAT ID *") },
                            placeholder = { Text("e.g., AABCU9603R") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("verify_tax_id")
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Official Business Phone *") },
                            placeholder = { Text("e.g., +91 98450 11223") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("verify_phone")
                        )

                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Official Business Email *") },
                            placeholder = { Text("e.g., accounts@company.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("verify_email")
                        )

                        OutlinedTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = { Text("Registered Business Address *") },
                            placeholder = { Text("Street, City, State, Postal Code") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("verify_address")
                        )

                        OutlinedTextField(
                            value = websiteUrl,
                            onValueChange = { websiteUrl = it },
                            label = { Text("Company Website / App URL (Optional)") },
                            placeholder = { Text("https://mybusiness.com") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(Modifier.height(4.dp))

                        Button(
                            onClick = {
                                if (liveReport.isValidCompany) {
                                    onSaveProfile(
                                        settings.copy(
                                            businessName = businessName.trim(),
                                            companyType = companyType.name,
                                            registrationNumber = registrationNumber.trim().uppercase(),
                                            taxId = taxId.trim().uppercase(),
                                            businessPhone = phone.trim(),
                                            businessEmail = email.trim(),
                                            businessAddress = address.trim(),
                                            websiteUrl = websiteUrl.trim(),
                                            verificationStatus = VerificationStatus.VERIFIED.name,
                                            companySetupCompleted = true,
                                            startupStage = false
                                        ),
                                        "Company verified & saved successfully!"
                                    )
                                    onContinueAfterSetup()
                                } else {
                                    showNewCompanyPrompt = true
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_submit_button")
                        ) {
                            Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (liveReport.isValidCompany) "Verify & Save Company" else "Validate & Continue")
                        }

                        OutlinedButton(
                            onClick = { mode = VerificationViewMode.STARTUP_ADVISOR },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_startup_advisor_button")
                        ) {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Just Starting Out? Get Expert Advice")
                        }
                    }
                }
            }
        } else {
            // Startup Expert Advisor View
            item {
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, tint = AmberPending, modifier = Modifier.size(26.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Expert Launch Advisor for New Companies", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Don't have your GSTIN or corporate registration yet? Follow this practical expert roadmap to launch legally, price profitably, and operate cleanly in NexERP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = {
                            val safeName = businessName.trim().ifBlank {
                                settings.businessName.ifBlank { "My New Venture" }
                            }
                            onSaveProfile(
                                settings.copy(
                                    businessName = safeName,
                                    companyType = CompanyType.STARTUP_NEW.name,
                                    registrationNumber = registrationNumber.trim().uppercase(),
                                    taxId = taxId.trim().uppercase(),
                                    businessPhone = phone.trim(),
                                    businessEmail = email.trim(),
                                    businessAddress = address.trim(),
                                    websiteUrl = websiteUrl.trim(),
                                    verificationStatus = VerificationStatus.NEW_VENTURE_ADVISORY.name,
                                    companySetupCompleted = true,
                                    startupStage = true
                                ),
                                "Saved in New Company Advisory Mode — you can verify registration anytime in Settings."
                            )
                            onContinueAfterSetup()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("continue_as_new_company_button")
                    ) {
                        Text(if (isFirstTimeSetup) "Save as New Company & Continue Tour" else "Save New Company Mode")
                    }
                }
            }

            itemsIndexed(STARTUP_ADVICE_TRACKS, key = { _, t -> t.id }) { _, track ->
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(track.icon, contentDescription = null, tint = IndigoExecutive, modifier = Modifier.size(22.dp))
                        Column(Modifier.weight(1f)) {
                            Text(track.title, style = MaterialTheme.typography.titleSmall)
                            Text(track.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    HorizontalDivider()
                    Spacer(Modifier.height(6.dp))
                    track.steps.forEachIndexed { stepIdx, stepText ->
                        val key = "${track.id}_$stepIdx"
                        val checked = checklistState[key] ?: false
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { checklistState[key] = it }
                            )
                            Text(
                                text = stepText,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 12.dp, end = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewCompanyPrompt) {
        AlertDialog(
            onDismissRequest = { showNewCompanyPrompt = false },
            title = { Text("Company Details Incomplete") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "NexERP detected missing or unverified company details (${liveReport.missingCriticalDetails.joinToString(", ").ifBlank { "format check needed" }}).",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "Is this just a new company that hasn't completed formal registrations yet? We can unlock Advisory Mode and share expert setup advice to help you launch.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewCompanyPrompt = false
                        companyType = CompanyType.STARTUP_NEW
                        mode = VerificationViewMode.STARTUP_ADVISOR
                    }
                ) {
                    Text("Yes, New Company — Get Advice")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewCompanyPrompt = false }) {
                    Text("Enter Missing Details")
                }
            }
        )
    }
}
