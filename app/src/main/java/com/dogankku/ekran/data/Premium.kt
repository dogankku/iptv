package com.dogankku.ekran.data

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
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.dogankku.ekran.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Premium ile açılan özellikler (paywall ekranında listelenir). */
enum class PremiumFeature(val title: String, val desc: String) {
    RECORDING("Kayıt", "Canlı yayını kaydet, rehberden ileri tarihli kayıt planla"),
    PROFILES("Profiller", "Aile bireyleri için ayrı favoriler; çocuk profili"),
    THEMES("Temalar", "Vurgu rengi ve saf siyah (OLED) tema"),
    SYNC("Senkron", "Listeler ve favoriler tüm cihazlarında"),
    MULTIVIEW("4'lü ekran", "Ücretsiz sürümde 2, Premium'da 4 kanal aynı anda"),
}

/**
 * Google Play tek seferlik satın alma.
 * Play Console'da "premium_lifetime" kimlikli, uygulama içi (tek seferlik) bir ürün oluşturulmalı.
 * Debug derlemelerinde Premium her zaman açıktır (test için).
 */
class Premium(context: Context, private val store: AppStore) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _active = MutableStateFlow(BuildConfig.DEBUG || store.premiumCached)
    val active: StateFlow<Boolean> = _active.asStateFlow()

    private val _price = MutableStateFlow<String?>(null)
    val price: StateFlow<String?> = _price.asStateFlow()

    private var details: ProductDetails? = null

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases -> if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty()) }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        if (client.isReady) return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) scope.launch { refresh() }
            }

            override fun onBillingServiceDisconnected() = Unit
        })
    }

    private suspend fun refresh() {
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT_ID)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            )
        ).build()
        details = client.queryProductDetails(params).productDetailsList?.firstOrNull()
        _price.value = details?.oneTimePurchaseOfferDetails?.formattedPrice

        val owned = client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        ).purchasesList
        handle(owned)
        // Satın alma iade edildiyse kilidi geri kapat
        if (owned.none { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }) {
            setActive(false)
        }
    }

    private fun handle(purchases: List<Purchase>) {
        purchases.filter { PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED }.forEach { p ->
            setActive(true)
            if (!p.isAcknowledged) scope.launch {
                client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build())
            }
        }
    }

    private fun setActive(v: Boolean) {
        store.premiumCached = v
        _active.value = BuildConfig.DEBUG || v
    }

    /** @return satın alma ekranı açıldıysa true; ürün yüklenemediyse false. */
    fun buy(activity: Activity): Boolean {
        val d = details ?: run { connect(); return false }
        val params = BillingFlowParams.newBuilder().setProductDetailsParamsList(
            listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())
        ).build()
        return client.launchBillingFlow(activity, params).responseCode == BillingClient.BillingResponseCode.OK
    }

    companion object {
        const val PRODUCT_ID = "premium_lifetime"
        /** Ücretsiz sürümde çoklu ekrandaki kanal sınırı. */
        const val FREE_MULTIVIEW = 2
    }
}
