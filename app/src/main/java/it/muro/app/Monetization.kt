package it.muro.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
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
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pubblicita' con ricompensa (AdMob + consenso UMP) e abbonamento Pro (Google Play Billing).
 * Tutto parte solo dopo un'azione dell'utente o all'apertura del pannello: niente SDK in background.
 */
object Monetization {

    private val main = Handler(Looper.getMainLooper())
    private val adsStarted = AtomicBoolean(false)
    private var rewarded: RewardedAd? = null
    private var loadingAd = false

    private var billing: BillingClient? = null
    private var pendingActivity: WeakReference<Activity>? = null
    private var appCtx: Context? = null
    private var onProChanged: (() -> Unit)? = null

    /** Da chiamare quando la schermata si chiude, per non tenerla in memoria. */
    fun detach() {
        pendingActivity = null
        onProChanged = null
    }

    private fun toast(c: Context, s: String) {
        Toast.makeText(c, s, Toast.LENGTH_LONG).show()
    }

    // ================= CONSENSO + PUBBLICITA' =================

    /** Chiede il consenso (se serve, ad esempio nello Spazio Economico Europeo) e poi avvia gli annunci. */
    fun prepareAds(a: Activity, ready: (() -> Unit)? = null) {
        val info = UserMessagingPlatform.getConsentInformation(a)
        val params = ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(
            a, params,
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(a) { _ ->
                    if (info.canRequestAds()) startAds(a)
                    ready?.invoke()
                }
            },
            { _ ->
                // se non si riesce a leggere lo stato, si usa quello gia' noto
                if (info.canRequestAds()) startAds(a)
                ready?.invoke()
            }
        )
        // consenso gia' ottenuto in una sessione precedente
        if (info.canRequestAds()) startAds(a)
    }

    fun privacyOptionsRequired(c: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(c).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(a: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(a) { _ -> }
    }

    private fun startAds(c: Context) {
        if (!adsStarted.compareAndSet(false, true)) return
        MobileAds.setRequestConfiguration(
            RequestConfiguration.Builder()
                .setMaxAdContentRating(RequestConfiguration.MAX_AD_CONTENT_RATING_T)
                .build()
        )
        MobileAds.initialize(c.applicationContext) { }
        loadAd(c.applicationContext)
    }

    private fun loadAd(c: Context) {
        if (loadingAd || rewarded != null || !adsStarted.get()) return
        loadingAd = true
        RewardedAd.load(c, BuildConfig.ADMOB_REWARDED, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) {
                rewarded = ad
                loadingAd = false
            }

            override fun onAdFailedToLoad(e: LoadAdError) {
                rewarded = null
                loadingAd = false
            }
        })
    }

    /** Guarda un annuncio: se arriva fino alla ricompensa, done(true). */
    fun watchAdForDayPass(a: Activity, done: (Boolean) -> Unit) {
        if (!adsStarted.get()) {
            toast(a, L.t("Sto preparando la pubblicità. Riprova tra un attimo."))
            prepareAds(a)
            done(false)
            return
        }
        val ad = rewarded
        if (ad == null) {
            toast(a, L.t("Nessun annuncio disponibile ora. Riprova tra poco."))
            loadAd(a.applicationContext)
            done(false)
            return
        }
        rewarded = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadAd(a.applicationContext)
                done(earned)
            }

            override fun onAdFailedToShowFullScreenContent(e: AdError) {
                loadAd(a.applicationContext)
                done(false)
            }
        }
        ad.show(a) { _ -> earned = true }
    }

    /**
     * Il pass di 24 ore costa Game.ADS_PER_PASS annunci di fila (circa un minuto in tutto).
     * Se il secondo non e' pronto entro 6 secondi, il pass si concede lo stesso: l'utente ha fatto la sua parte.
     */
    fun watchAdsForPass(a: Activity, left: Int, done: (Boolean) -> Unit) {
        watchAdForDayPass(a) { ok ->
            if (!ok) {
                done(false)
            } else if (left <= 1) {
                done(true)
            } else {
                toast(a, L.t("Ancora un annuncio e il pass è tuo."))
                var tries = 0
                val check = object : Runnable {
                    override fun run() {
                        if (rewarded != null) {
                            watchAdsForPass(a, left - 1, done)
                        } else if (++tries >= 12) {
                            done(true)
                        } else {
                            main.postDelayed(this, 500L)
                        }
                    }
                }
                main.postDelayed(check, 400L)
            }
        }
    }

    // ================= ABBONAMENTO PRO =================

    private val listener = PurchasesUpdatedListener { result, purchases ->
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            handle(purchases)
        } else if (result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) {
            pendingActivity?.get()?.let { toast(it, L.t("Acquisto non riuscito. Non hai pagato nulla.")) }
        }
    }

    private fun client(c: Context): BillingClient {
        val b = billing
        if (b != null) return b
        val nb = BillingClient.newBuilder(c.applicationContext)
            .setListener(listener)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build()
        billing = nb
        return nb
    }

    private fun connect(c: Context, then: (BillingClient) -> Unit) {
        val b = client(c)
        if (b.isReady) {
            then(b)
            return
        }
        b.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) {
                if (r.responseCode == BillingClient.BillingResponseCode.OK) main.post { then(b) }
            }

            override fun onBillingServiceDisconnected() {
                // si riconnette alla prossima richiesta
            }
        })
    }

    private fun handle(purchases: List<Purchase>) {
        val ctx = appCtx ?: return
        var pro = false
        for (p in purchases) {
            if (p.purchaseState == Purchase.PurchaseState.PURCHASED) {
                pro = true
                if (!p.isAcknowledged) {
                    client(ctx).acknowledgePurchase(
                        AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
                    ) { }
                }
            }
        }
        if (pro) {
            Entitlements.setPro(ctx, true)
            main.post { onProChanged?.invoke() }
        }
    }

    /** All'apertura del pannello: allinea lo stato Pro con quello di Google Play (acquisti, scadenze, rimborsi). */
    fun sync(a: Activity, changed: () -> Unit) {
        pendingActivity = WeakReference(a)
        appCtx = a.applicationContext
        onProChanged = changed
        connect(a) { b ->
            b.queryPurchasesAsync(
                QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
            ) { r, list ->
                if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                    val active = list.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                    if (active) handle(list)
                    if (active != Entitlements.isPro(a)) {
                        Entitlements.setPro(a, active)
                        main.post { changed() }
                    }
                }
            }
        }
    }

    /** Mostra i piani con prezzo e rinnovo, poi apre il pagamento di Google Play. */
    fun buyPro(a: Activity, done: (Boolean) -> Unit) {
        pendingActivity = WeakReference(a)
        appCtx = a.applicationContext
        connect(a) { b ->
            val products = listOf(BuildConfig.SKU_MONTHLY, BuildConfig.SKU_YEARLY).map {
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(it)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            }
            b.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(products).build()) { r, list ->
                main.post {
                    val details = list
                    if (r.responseCode != BillingClient.BillingResponseCode.OK || details.isEmpty()) {
                        toast(a, L.t("Gli abbonamenti non sono disponibili ora. Riprova più tardi."))
                        done(false)
                    } else {
                        showPlans(a, b, details.sortedBy { if (it.productId == BuildConfig.SKU_MONTHLY) 0 else 1 })
                        done(false)
                    }
                }
            }
        }
    }

    private fun offerOf(d: ProductDetails): ProductDetails.SubscriptionOfferDetails? =
        d.subscriptionOfferDetails?.firstOrNull()

    private fun priceText(d: ProductDetails): String {
        val o = offerOf(d) ?: return d.name
        val phase = o.pricingPhases.pricingPhaseList.lastOrNull() ?: return d.name
        val per = when (phase.billingPeriod) {
            "P1M" -> L.t("al mese")
            "P1Y" -> L.t("all'anno")
            else -> ""
        }
        return d.name + "  ·  " + phase.formattedPrice + " " + per
    }

    private fun showPlans(a: Activity, b: BillingClient, list: List<ProductDetails>) {
        val items = list.map { priceText(it) }.toTypedArray()
        AlertDialog.Builder(a)
            .setTitle(L.t("Argina Pro"))
            .setMessage(
                L.t("Blocco continuo di feed, Reels e Shorts. L'abbonamento si rinnova da solo fino a quando non lo disdici. Puoi disdire in qualsiasi momento da Google Play > Pagamenti e abbonamenti > Abbonamenti.")
            )
            .setItems(items) { _, which ->
                val d = list[which]
                val token = offerOf(d)?.offerToken ?: return@setItems
                val pdp = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(d)
                    .setOfferToken(token)
                    .build()
                b.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(pdp)).build())
            }
            .setNegativeButton(L.t("Chiudi"), null)
            .show()
    }
}
