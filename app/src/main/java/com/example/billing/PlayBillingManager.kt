package com.example.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.config.BillingConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

data class SubscriptionPlanUi(
    val productId: String,
    val title: String,
    val formattedPrice: String,
    val hasFreeTrial: Boolean,
    val trialLabel: String?,
    val productDetails: ProductDetails?,
    val offerToken: String?
)

data class BillingUiSnapshot(
    val isConnected: Boolean = false,
    val isLoading: Boolean = false,
    val plans: List<SubscriptionPlanUi> = defaultPlaceholderPlans(),
    val statusMessage: String? = null
) {
    companion object {
        fun defaultPlaceholderPlans(): List<SubscriptionPlanUi> = listOf(
            SubscriptionPlanUi(
                productId = BillingConfig.SUB_MONTHLY_PRODUCT_ID,
                title = "Monthly Pro",
                formattedPrice = BillingConfig.FALLBACK_MONTHLY_PRICE,
                hasFreeTrial = true,
                trialLabel = "7-day free trial",
                productDetails = null,
                offerToken = null
            ),
            SubscriptionPlanUi(
                productId = BillingConfig.SUB_YEARLY_PRODUCT_ID,
                title = "Yearly Pro",
                formattedPrice = BillingConfig.FALLBACK_YEARLY_PRICE,
                hasFreeTrial = true,
                trialLabel = "7-day free trial • Save 33%",
                productDetails = null,
                offerToken = null
            )
        )
    }
}

@Singleton
class PlayBillingManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val entitlementManager: EntitlementManager
) : PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _billingSnapshot = MutableStateFlow(BillingUiSnapshot())
    val billingSnapshot: StateFlow<BillingUiSnapshot> = _billingSnapshot.asStateFlow()

    private val billingClient: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enableAutoServiceReconnection()
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun connectAndRefresh() {
        if (billingClient.isReady) {
            queryPlans()
            restorePurchases()
            return
        }
        _billingSnapshot.value = _billingSnapshot.value.copy(isLoading = true, statusMessage = null)
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _billingSnapshot.value = _billingSnapshot.value.copy(isConnected = true, isLoading = false)
                    queryPlans()
                    restorePurchases()
                } else {
                    _billingSnapshot.value = _billingSnapshot.value.copy(
                        isConnected = false,
                        isLoading = false,
                        statusMessage = "Offline or Play Store unavailable — showing cached plan details."
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _billingSnapshot.value = _billingSnapshot.value.copy(isConnected = false, isLoading = false)
            }
        })
    }

    fun queryPlans() {
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingConfig.SUB_MONTHLY_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.SUBS)
                .build(),
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(BillingConfig.SUB_YEARLY_PRODUCT_ID)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsResult ->
            val detailsList = detailsResult.productDetailsList
            if (result.responseCode == BillingClient.BillingResponseCode.OK && detailsList.isNotEmpty()) {
                val mapped = detailsList.map { pd ->
                    val offers = pd.subscriptionOfferDetails.orEmpty()
                    val trialOffer = offers.firstOrNull { offer ->
                        offer.offerTags.contains(BillingConfig.FREE_TRIAL_OFFER_TAG) ||
                            offer.pricingPhases.pricingPhaseList.any { it.priceAmountMicros == 0L }
                    }
                    val selectedOffer = trialOffer ?: offers.firstOrNull()
                    val paidPhase = selectedOffer?.pricingPhases?.pricingPhaseList
                        ?.lastOrNull { it.priceAmountMicros > 0L }
                        ?: selectedOffer?.pricingPhases?.pricingPhaseList?.lastOrNull()

                    SubscriptionPlanUi(
                        productId = pd.productId,
                        title = pd.name.ifBlank { pd.title },
                        formattedPrice = paidPhase?.formattedPrice ?: BillingConfig.FALLBACK_MONTHLY_PRICE,
                        hasFreeTrial = trialOffer != null,
                        trialLabel = if (trialOffer != null) "Includes free trial" else null,
                        productDetails = pd,
                        offerToken = selectedOffer?.offerToken
                    )
                }
                _billingSnapshot.value = _billingSnapshot.value.copy(plans = mapped, isLoading = false)
            }
        }
    }

    fun launchPurchase(activity: Activity, plan: SubscriptionPlanUi) {
        val pd = plan.productDetails
        val offerToken = plan.offerToken
        if (pd == null || offerToken == null) {
            _billingSnapshot.value = _billingSnapshot.value.copy(
                statusMessage = "Configure Play Console product IDs in BillingConfig.kt to test live checkout."
            )
            return
        }

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(pd)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        billingClient.launchBillingFlow(activity, flowParams)
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            connectAndRefresh()
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                scope.launch {
                    handlePurchases(purchases, isRestore = true)
                }
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (!purchases.isNullOrEmpty()) {
                    scope.launch { handlePurchases(purchases, isRestore = false) }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _billingSnapshot.value = _billingSnapshot.value.copy(statusMessage = "Purchase cancelled.")
            }
            else -> {
                _billingSnapshot.value = _billingSnapshot.value.copy(
                    statusMessage = "Billing update: ${result.debugMessage}"
                )
            }
        }
    }

    private suspend fun handlePurchases(purchases: List<Purchase>, isRestore: Boolean) {
        val activePurchase = purchases.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        if (activePurchase == null) {
            if (isRestore) {
                entitlementManager.updateFromBilling(isPro = false, productId = null)
                _billingSnapshot.value = _billingSnapshot.value.copy(
                    statusMessage = "No active Play subscription found."
                )
            }
            return
        }

        if (!activePurchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(activePurchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ackParams) { }
        }

        val productId = activePurchase.products.firstOrNull()
        entitlementManager.updateFromBilling(isPro = true, productId = productId)
        _billingSnapshot.value = _billingSnapshot.value.copy(
            statusMessage = if (isRestore) "Subscription restored." else "Voice Agent Pro activated."
        )
    }
}
