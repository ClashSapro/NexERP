package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.ErpRepository
import com.example.data.ErpTransactionRepository
import com.example.model.BusinessSettings
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.ui.components.ErpTopBar
import com.example.ui.components.LiveAppTourOverlay
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.LocalTourController
import com.example.ui.components.rememberTourController
import com.example.ui.components.tourTarget
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompanyVerificationScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EmployeesScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.FeatureHelpScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.MoreHubScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StorefrontScreen
import com.example.ui.screens.SuppliersScreen
import com.example.ui.theme.NexErpTheme
import com.example.util.observeNetworkConnectivity
import com.example.viewmodel.ErpViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

object NexErpRoutes {
    const val DASHBOARD = "dashboard"
    const val SALES = "sales"
    const val INVENTORY = "inventory"
    const val PURCHASES = "purchases"
    const val MORE = "more"
    const val PRODUCTS = "products"
    const val CUSTOMERS = "customers"
    const val SUPPLIERS = "suppliers"
    const val EMPLOYEES = "employees"
    const val EXPENSES = "expenses"
    const val REPORTS = "reports"
    const val NOTIFICATIONS = "notifications"
    const val SETTINGS = "settings"
    const val STOREFRONT = "storefront"
    const val COMPANY_VERIFICATION = "company_verification"
    const val STARTUP_ADVISOR = "startup_advisor"
    const val HELP_GUIDE = "help_guide"
}

private data class TopTabItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val TopTabs = listOf(
    TopTabItem(NexErpRoutes.DASHBOARD, "Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    TopTabItem(NexErpRoutes.SALES, "Sales", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    TopTabItem(NexErpRoutes.INVENTORY, "Inventory", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    TopTabItem(NexErpRoutes.PURCHASES, "Purchases", Icons.Filled.LocalShipping, Icons.Outlined.LocalShipping),
    TopTabItem(NexErpRoutes.MORE, "More", Icons.Filled.GridView, Icons.Outlined.GridView)
)

@Composable
fun NexErpAppRoot(auth: FirebaseAuth = Firebase.auth) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = {},
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        NexErpTheme {
            AuthScreen(onAuthSuccess = {})
        }
    } else {
        key(user.uid) {
            AuthenticatedNexErpShell(
                user = user,
                onRequestSignOut = {
                    signOut(credentialManager, scope)
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedNexErpShell(
    user: FirebaseUser,
    onRequestSignOut: () -> Unit
) {
    val context = LocalContext.current
    val uid = user.uid

    val erpViewModel: ErpViewModel = viewModel(
        key = uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ErpViewModel(
                    repository = ErpRepository(db),
                    txRepository = ErpTransactionRepository(db),
                    currentUserId = uid,
                    userDisplayName = user.displayName ?: "Administrator",
                    userEmail = user.email ?: ""
                )
            }
        }
    )

    val settingsState by erpViewModel.settingsState.collectAsStateWithLifecycle()
    val settings = (settingsState as? UiState.Success)?.data ?: BusinessSettings(userId = uid)
    val categoriesState by erpViewModel.categoriesState.collectAsStateWithLifecycle()
    val productsState by erpViewModel.productsState.collectAsStateWithLifecycle()
    val customersState by erpViewModel.customersState.collectAsStateWithLifecycle()
    val suppliersState by erpViewModel.suppliersState.collectAsStateWithLifecycle()
    val employeesState by erpViewModel.employeesState.collectAsStateWithLifecycle()
    val invoicesState by erpViewModel.invoicesState.collectAsStateWithLifecycle()
    val salesPaymentsState by erpViewModel.salesPaymentsState.collectAsStateWithLifecycle()
    val purchasesState by erpViewModel.purchasesState.collectAsStateWithLifecycle()
    val purchasePaymentsState by erpViewModel.purchasePaymentsState.collectAsStateWithLifecycle()
    val expensesState by erpViewModel.expensesState.collectAsStateWithLifecycle()
    val notificationsState by erpViewModel.notificationsState.collectAsStateWithLifecycle()
    val auditLogsState by erpViewModel.auditLogsState.collectAsStateWithLifecycle()
    val storefrontIntegrationsState by erpViewModel.storefrontIntegrationsState.collectAsStateWithLifecycle()
    val storefrontOrdersState by erpViewModel.storefrontOrdersState.collectAsStateWithLifecycle()
    val isSyncingStorefront by erpViewModel.isSyncingStorefront.collectAsStateWithLifecycle()
    val dashboardMetrics by erpViewModel.dashboardMetrics.collectAsStateWithLifecycle()
    val isBusy by erpViewModel.isBusy.collectAsStateWithLifecycle()

    val isOnline by remember(context) { observeNetworkConnectivity(context) }
        .collectAsStateWithLifecycle(initialValue = true)

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(Unit) {
        erpViewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val darkTheme = when (settings.resolvedThemeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: NexErpRoutes.DASHBOARD

    var pendingInvoiceId by remember { mutableStateOf<String?>(null) }
    var openNewSaleFlag by remember { mutableStateOf(false) }
    var pendingPurchaseId by remember { mutableStateOf<String?>(null) }

    val unreadNotifications = (notificationsState as? UiState.Success)?.data?.count { !it.read } ?: 0
    val topTabRoutes = remember { TopTabs.map { it.route }.toSet() }
    val isTopLevel = currentRoute in topTabRoutes

    val screenTitle = when (currentRoute) {
        NexErpRoutes.DASHBOARD -> "NexERP Dashboard"
        NexErpRoutes.SALES -> "Sales & POS Billing"
        NexErpRoutes.INVENTORY -> "Inventory Control"
        NexErpRoutes.PURCHASES -> "Purchases & Procurement"
        NexErpRoutes.MORE -> "More Modules"
        NexErpRoutes.PRODUCTS -> "Products & Categories"
        NexErpRoutes.CUSTOMERS -> "Customers"
        NexErpRoutes.SUPPLIERS -> "Suppliers"
        NexErpRoutes.EMPLOYEES -> "Employees & Roles"
        NexErpRoutes.EXPENSES -> "Business Expenses"
        NexErpRoutes.REPORTS -> "Reports & Analytics"
        NexErpRoutes.NOTIFICATIONS -> "Notifications"
        NexErpRoutes.SETTINGS -> "Settings & Audit"
        NexErpRoutes.STOREFRONT -> "Website & Storefront Sync"
        NexErpRoutes.COMPANY_VERIFICATION -> "Company Verification"
        NexErpRoutes.STARTUP_ADVISOR -> "New Company Expert Advice"
        NexErpRoutes.HELP_GUIDE -> "Feature Help & User Guide"
        else -> "NexERP"
    }

    fun navigateTopTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NexErpTheme(darkTheme = darkTheme) {
        when {
            settingsState is UiState.Loading -> {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { padding ->
                    Box(
                        modifier = Modifier.fillMaxSize().padding(padding)
                    ) {
                        LoadingCenterPanel("Setting up your NexERP workspace...")
                    }
                }
            }
            settingsState is UiState.Success && !settings.companySetupCompleted -> {
                Scaffold(
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(snackbarHostState) },
                    topBar = {
                        ErpTopBar(
                            title = "Company Setup & Verification",
                            isOnline = isOnline,
                            activeRole = settings.resolvedActiveRole,
                            unreadNotifications = 0,
                            onNotificationsClick = null,
                            actions = {
                                androidx.compose.material3.TextButton(onClick = onRequestSignOut) {
                                    Text("Sign Out")
                                }
                            }
                        )
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        CompanyVerificationScreen(
                            settings = settings,
                            isFirstTimeSetup = true,
                            onSaveProfile = { updated, msg ->
                                erpViewModel.saveCompanyVerificationProfile(updated, msg)
                            }
                        )
                    }
                }
            }
            else -> {
                val tourController = rememberTourController()
                var rootOrigin by remember { mutableStateOf(Offset.Zero) }
                var autoStartedTour by remember { mutableStateOf(false) }

                LaunchedEffect(settingsState) {
                    val s = (settingsState as? UiState.Success)?.data
                    if (s != null && s.companySetupCompleted && !s.onboardingCompleted && !autoStartedTour) {
                        autoStartedTour = true
                        tourController.start(firstLogin = true)
                    }
                }

                LaunchedEffect(tourController.isActive, tourController.currentStepIndex) {
                    if (tourController.isActive) {
                        val targetRoute = tourController.currentStep.route
                        if (currentRoute != targetRoute) {
                            if (targetRoute in topTabRoutes) {
                                navigateTopTab(targetRoute)
                            } else {
                                navController.navigate(targetRoute) {
                                    launchSingleTop = true
                                }
                            }
                        }
                    }
                }

                val finishTour = {
                    if (!settings.onboardingCompleted) {
                        erpViewModel.completeAppWalkthrough()
                    }
                    navigateTopTab(NexErpRoutes.DASHBOARD)
                }

                BackHandler(enabled = tourController.isActive) {
                    if (tourController.currentStepIndex > 0) {
                        tourController.previous()
                    } else {
                        tourController.finish(finishTour)
                    }
                }

                CompositionLocalProvider(LocalTourController provides tourController) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onGloballyPositioned { rootOrigin = it.positionInRoot() }
                    ) {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val useRail = maxWidth >= 700.dp

                    Scaffold(
                        contentWindowInsets = WindowInsets.safeDrawing,
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            ErpTopBar(
                                title = screenTitle,
                                isOnline = isOnline,
                                activeRole = settings.resolvedActiveRole,
                                unreadNotifications = unreadNotifications,
                                onNotificationsClick = { navController.navigate(NexErpRoutes.NOTIFICATIONS) },
                                onBackClick = if (!isTopLevel) { { navController.popBackStack() } } else null
                            )
                        },
                        bottomBar = {
                            if (!useRail && isTopLevel) {
                                NavigationBar {
                                    TopTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationBarItem(
                                            selected = selected,
                                            onClick = { navigateTopTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label, maxLines = 1) },
                                            modifier = Modifier
                                                .tourTarget("nav_${tab.route}")
                                                .testTag("nav_${tab.route}")
                                        )
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            if (useRail) {
                                NavigationRail {
                                    TopTabs.forEach { tab ->
                                        val selected = currentRoute == tab.route
                                        NavigationRailItem(
                                            selected = selected,
                                            onClick = { navigateTopTab(tab.route) },
                                            icon = {
                                                Icon(
                                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                    contentDescription = tab.label
                                                )
                                            },
                                            label = { Text(tab.label) },
                                            modifier = Modifier.tourTarget("nav_${tab.route}")
                                        )
                                    }
                                }
                            }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = NexErpRoutes.DASHBOARD
                        ) {
                            composable(NexErpRoutes.DASHBOARD) {
                                DashboardScreen(
                                    metrics = dashboardMetrics,
                                    settings = settings,
                                    productsState = productsState,
                                    invoicesState = invoicesState,
                                    onNavigateToNewSale = {
                                        openNewSaleFlag = true
                                        navigateTopTab(NexErpRoutes.SALES)
                                    },
                                    onNavigateToInvoice = { id ->
                                        pendingInvoiceId = id
                                        navigateTopTab(NexErpRoutes.SALES)
                                    },
                                    onNavigateToInventory = { navigateTopTab(NexErpRoutes.INVENTORY) },
                                    onNavigateToReports = { navController.navigate(NexErpRoutes.REPORTS) },
                                    onNavigateToStorefront = { navController.navigate(NexErpRoutes.STOREFRONT) },
                                    onSeedSampleData = { erpViewModel.seedSampleData() },
                                    isBusy = isBusy
                                )
                            }

                            composable(NexErpRoutes.SALES) {
                                SalesScreen(
                                    invoicesState = invoicesState,
                                    paymentsState = salesPaymentsState,
                                    productsState = productsState,
                                    customersState = customersState,
                                    settings = settings,
                                    initialInvoiceId = pendingInvoiceId,
                                    openNewSaleInitially = openNewSaleFlag,
                                    onCreateQuickCustomer = erpViewModel::createQuickCustomer,
                                    onCreateSale = erpViewModel::createSaleInvoice,
                                    onRecordPayment = erpViewModel::recordSalePayment,
                                    onCancelInvoice = erpViewModel::cancelSaleInvoice,
                                    onMessage = erpViewModel::emitMessage,
                                    isBusy = isBusy
                                )
                                DisposableEffect(Unit) {
                                    onDispose {
                                        pendingInvoiceId = null
                                        openNewSaleFlag = false
                                    }
                                }
                            }

                            composable(NexErpRoutes.INVENTORY) {
                                InventoryScreen(
                                    productsState = productsState,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    onExportMessage = erpViewModel::emitMessage
                                )
                            }

                            composable(NexErpRoutes.PURCHASES) {
                                PurchasesScreen(
                                    purchasesState = purchasesState,
                                    purchasePaymentsState = purchasePaymentsState,
                                    suppliersState = suppliersState,
                                    productsState = productsState,
                                    employeesState = employeesState,
                                    settings = settings,
                                    initialPurchaseId = pendingPurchaseId,
                                    onCreatePurchase = erpViewModel::createPurchaseOrder,
                                    onCompletePurchase = erpViewModel::completePurchaseOrder,
                                    onRecordPayment = erpViewModel::recordPurchasePayment,
                                    isBusy = isBusy
                                )
                                DisposableEffect(Unit) {
                                    onDispose { pendingPurchaseId = null }
                                }
                            }

                            composable(NexErpRoutes.MORE) {
                                MoreHubScreen(
                                    activeRole = settings.resolvedActiveRole,
                                    unreadNotifications = unreadNotifications,
                                    onNavigateProducts = { navController.navigate(NexErpRoutes.PRODUCTS) },
                                    onNavigateCustomers = { navController.navigate(NexErpRoutes.CUSTOMERS) },
                                    onNavigateSuppliers = { navController.navigate(NexErpRoutes.SUPPLIERS) },
                                    onNavigateEmployees = { navController.navigate(NexErpRoutes.EMPLOYEES) },
                                    onNavigateExpenses = { navController.navigate(NexErpRoutes.EXPENSES) },
                                    onNavigateReports = { navController.navigate(NexErpRoutes.REPORTS) },
                                    onNavigateStorefront = { navController.navigate(NexErpRoutes.STOREFRONT) },
                                    onNavigateNotifications = { navController.navigate(NexErpRoutes.NOTIFICATIONS) },
                                    onNavigateSettings = { navController.navigate(NexErpRoutes.SETTINGS) }
                                )
                            }

                            composable(NexErpRoutes.PRODUCTS) {
                                ProductsScreen(
                                    productsState = productsState,
                                    categoriesState = categoriesState,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    activeRole = settings.resolvedActiveRole,
                                    onSaveProduct = erpViewModel::saveProduct,
                                    onDeleteProduct = erpViewModel::deleteProduct,
                                    onCreateCategory = erpViewModel::createCategory,
                                    onDeleteCategory = erpViewModel::deleteCategory
                                )
                            }

                            composable(NexErpRoutes.CUSTOMERS) {
                                CustomersScreen(
                                    customersState = customersState,
                                    invoicesState = invoicesState,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    activeRole = settings.resolvedActiveRole,
                                    onSaveCustomer = erpViewModel::saveCustomer,
                                    onDeleteCustomer = erpViewModel::deleteCustomer,
                                    onOpenInvoice = { id ->
                                        pendingInvoiceId = id
                                        navigateTopTab(NexErpRoutes.SALES)
                                    }
                                )
                            }

                            composable(NexErpRoutes.SUPPLIERS) {
                                SuppliersScreen(
                                    suppliersState = suppliersState,
                                    purchasesState = purchasesState,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    activeRole = settings.resolvedActiveRole,
                                    onSaveSupplier = erpViewModel::saveSupplier,
                                    onDeleteSupplier = erpViewModel::deleteSupplier,
                                    onOpenPurchase = { id ->
                                        pendingPurchaseId = id
                                        navigateTopTab(NexErpRoutes.PURCHASES)
                                    }
                                )
                            }

                            composable(NexErpRoutes.EMPLOYEES) {
                                EmployeesScreen(
                                    employeesState = employeesState,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    activeRole = settings.resolvedActiveRole,
                                    onSaveEmployee = erpViewModel::saveEmployee,
                                    onDeleteEmployee = erpViewModel::deleteEmployee
                                )
                            }

                            composable(NexErpRoutes.EXPENSES) {
                                ExpensesScreen(
                                    expensesState = expensesState,
                                    settings = settings,
                                    onSaveExpense = erpViewModel::saveExpense,
                                    onDeleteExpense = erpViewModel::deleteExpense
                                )
                            }

                            composable(NexErpRoutes.REPORTS) {
                                ReportsScreen(
                                    invoicesState = invoicesState,
                                    purchasesState = purchasesState,
                                    expensesState = expensesState,
                                    productsState = productsState,
                                    settings = settings,
                                    onMessage = erpViewModel::emitMessage
                                )
                            }

                            composable(NexErpRoutes.NOTIFICATIONS) {
                                NotificationsScreen(
                                    notificationsState = notificationsState,
                                    onMarkRead = erpViewModel::markNotificationRead,
                                    onMarkAllRead = erpViewModel::markAllNotificationsRead
                                )
                            }

                            composable(NexErpRoutes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    userEmail = user.email ?: "",
                                    userName = user.displayName ?: "",
                                    auditLogsState = auditLogsState,
                                    onSaveSettings = erpViewModel::saveSettings,
                                    onSwitchRole = { role -> erpViewModel.switchRole(role) },
                                    onThemeChange = { mode -> erpViewModel.updateThemeMode(mode.name) },
                                    onSeedSampleData = { erpViewModel.seedSampleData() },
                                    onOpenFeatureHelp = { navController.navigate(NexErpRoutes.HELP_GUIDE) },
                                    onReplayWalkthrough = { tourController.start(firstLogin = false) },
                                    onOpenCompanyVerification = { navController.navigate(NexErpRoutes.COMPANY_VERIFICATION) },
                                    onOpenStartupAdvisor = { navController.navigate(NexErpRoutes.STARTUP_ADVISOR) },
                                    onSignOut = onRequestSignOut
                                )
                            }

                            composable(NexErpRoutes.HELP_GUIDE) {
                                FeatureHelpScreen(
                                    onReplayWalkthrough = { tourController.start(firstLogin = false) },
                                    onOpenVerification = { navController.navigate(NexErpRoutes.COMPANY_VERIFICATION) },
                                    onOpenAdvisor = { navController.navigate(NexErpRoutes.STARTUP_ADVISOR) }
                                )
                            }

                            composable(NexErpRoutes.COMPANY_VERIFICATION) {
                                CompanyVerificationScreen(
                                    settings = settings,
                                    isFirstTimeSetup = false,
                                    initialAdvisorTab = false,
                                    onSaveProfile = { updated, msg ->
                                        erpViewModel.saveCompanyVerificationProfile(updated, msg)
                                    },
                                    onContinueAfterSetup = { navController.popBackStack() }
                                )
                            }

                            composable(NexErpRoutes.STARTUP_ADVISOR) {
                                CompanyVerificationScreen(
                                    settings = settings,
                                    isFirstTimeSetup = false,
                                    initialAdvisorTab = true,
                                    onSaveProfile = { updated, msg ->
                                        erpViewModel.saveCompanyVerificationProfile(updated, msg)
                                    },
                                    onContinueAfterSetup = { navController.popBackStack() }
                                )
                            }

                            composable(NexErpRoutes.STOREFRONT) {
                                StorefrontScreen(
                                    currentUserId = uid,
                                    currencySymbol = settings.currencySymbol.ifBlank { "₹" },
                                    activeRole = settings.resolvedActiveRole,
                                    integrationsState = storefrontIntegrationsState,
                                    ordersState = storefrontOrdersState,
                                    productsState = productsState,
                                    isSyncing = isSyncingStorefront,
                                    onSaveIntegration = erpViewModel::saveStorefrontIntegration,
                                    onDeleteIntegration = erpViewModel::deleteStorefrontIntegration,
                                    onSyncStoreNow = erpViewModel::syncStorefrontNow,
                                    onRetryOrder = erpViewModel::retryStorefrontOrder,
                                    onSubmitOrderJson = erpViewModel::submitWebhookOrderJson,
                                    onOpenLinkedInvoice = { invId ->
                                        pendingInvoiceId = invId
                                        navigateTopTab(NexErpRoutes.SALES)
                                    },
                                    onMessage = erpViewModel::emitMessage
                                )
                            }
                        }
                    }
                }
            }
                        }

                        LiveAppTourOverlay(
                            controller = tourController,
                            rootOrigin = rootOrigin,
                            businessName = settings.businessName,
                            onFinish = finishTour
                        )
                    }
                }
            }
        }
    }
}
