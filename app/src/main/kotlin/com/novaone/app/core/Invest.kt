package com.novaone.app.core

import java.time.LocalDate

/** A recorded buy/sell. Amounts are absolute (BDT), already including whatever the user typed. */
data class TradeRec(
    val side: String, // "BUY" | "SELL"
    val qty: Int,
    val price: Double,
    val fees: Double,
    val commission: Double,
    val other: Double,
    val epochDay: Long
) {
    val charges: Double get() = fees + commission + other
}

/** Open position under the weighted-average-cost method. */
data class Holding(
    val code: String,
    val qty: Int,
    val totalCost: Double,        // total all-inclusive acquisition cost of the shares still held
    val grossMarketValue: Double, // qty × original market purchase price (no charges)
    val realizedPL: Double,       // net of selling charges, across all closed quantity
    val totalBoughtQty: Int,
    val totalSoldQty: Int,
    val netSaleProceeds: Double
) {
    /** Actual all-inclusive cost per share (weighted average). */
    val avgCost: Double get() = if (qty > 0) totalCost / qty else 0.0

    /** Original market purchase price per share (weighted average, without fees/commission). */
    val avgMarketPrice: Double get() = if (qty > 0) grossMarketValue / qty else 0.0
}

object Invest {
    /** Share Purchase Value = shares × price. */
    fun purchaseValue(qty: Int, price: Double) = qty * price

    /** Total Acquisition Cost = purchase value + transaction fees + brokerage commission + other charges. */
    fun acquisitionCost(qty: Int, price: Double, fees: Double, commission: Double, other: Double) =
        purchaseValue(qty, price) + fees + commission + other

    /** Actual cost per share = total acquisition cost ÷ shares. */
    fun actualCostPerShare(qty: Int, price: Double, fees: Double, commission: Double, other: Double): Double =
        if (qty <= 0) 0.0 else acquisitionCost(qty, price, fees, commission, other) / qty

    /** Net sale proceeds = gross sale value − selling commission, fees and other charges. */
    fun netProceeds(qty: Int, price: Double, fees: Double, commission: Double, other: Double) =
        qty * price - (fees + commission + other)

    /**
     * Weighted-average-cost accounting, applied in date order. Selling reduces the total cost by the
     * current average cost × sold quantity; realized P/L = net proceeds − that cost.
     */
    fun position(code: String, trades: List<TradeRec>): Holding {
        var qty = 0
        var cost = 0.0
        var gross = 0.0
        var realized = 0.0
        var bought = 0
        var sold = 0
        var proceeds = 0.0
        for (t in trades.sortedBy { it.epochDay }) {
            if (t.side == "BUY") {
                cost += acquisitionCost(t.qty, t.price, t.fees, t.commission, t.other)
                gross += purchaseValue(t.qty, t.price)
                qty += t.qty
                bought += t.qty
            } else {
                val sq = minOf(t.qty, qty)
                if (sq <= 0) continue
                val avg = cost / qty
                val grossAvg = gross / qty
                // charges scale if the sale was clamped
                val scale = sq.toDouble() / t.qty
                val net = netProceeds(sq, t.price, t.fees * scale, t.commission * scale, t.other * scale)
                realized += net - avg * sq
                proceeds += net
                cost -= avg * sq
                gross -= grossAvg * sq
                qty -= sq
                sold += sq
                if (qty == 0) { cost = 0.0; gross = 0.0 }
            }
        }
        return Holding(code, qty, cost, gross, realized, bought, sold, proceeds)
    }

    fun unrealized(h: Holding, ltp: Double?): Double? = if (ltp == null) null else h.qty * ltp - h.totalCost

    fun returnPct(h: Holding, ltp: Double?): Double? {
        val u = unrealized(h, ltp) ?: return null
        return if (h.totalCost > 0) u / h.totalCost * 100.0 else null
    }
}

// ---------------------------------------------------------------- personal-finance analysis

data class Txn(val type: String, val amount: Double, val category: String, val epochDay: Long)

data class MonthAnalysis(
    val income: Double,
    val expense: Double,
    val net: Double,
    val count: Int,
    val topCategory: String?,
    val topCategoryAmount: Double,
    val maxExpense: Double,
    val maxExpenseCategory: String?,
    val prevExpense: Double?,
    val prevIncome: Double?,
    val hasPrevData: Boolean
)

object MoneyAnalysis {
    /** Last 30 days = [today-29, today]; previous period = the 30 days before that. Uses recorded data only. */
    fun last30(all: List<Txn>, today: LocalDate): MonthAnalysis {
        val end = today.toEpochDay()
        val start = end - 29
        val prevStart = start - 30
        val cur = all.filter { it.epochDay in start..end }
        val prev = all.filter { it.epochDay in prevStart until start }
        val exp = cur.filter { it.type == "EXPENSE" }
        val byCat = exp.groupBy { it.category }.mapValues { e -> e.value.sumOf { it.amount } }
        val top = byCat.maxByOrNull { it.value }
        val maxE = exp.maxByOrNull { it.amount }
        return MonthAnalysis(
            income = cur.filter { it.type == "INCOME" }.sumOf { it.amount },
            expense = exp.sumOf { it.amount },
            net = cur.filter { it.type == "INCOME" }.sumOf { it.amount } - exp.sumOf { it.amount },
            count = cur.size,
            topCategory = top?.key,
            topCategoryAmount = top?.value ?: 0.0,
            maxExpense = maxE?.amount ?: 0.0,
            maxExpenseCategory = maxE?.category,
            prevExpense = if (prev.isNotEmpty()) prev.filter { it.type == "EXPENSE" }.sumOf { it.amount } else null,
            prevIncome = if (prev.isNotEmpty()) prev.filter { it.type == "INCOME" }.sumOf { it.amount } else null,
            hasPrevData = prev.isNotEmpty()
        )
    }

    fun summary(a: MonthAnalysis, sym: String, lang: String): String {
        if (a.count == 0) return pick(lang, "No transactions recorded in the last 30 days.", "গত ৩০ দিনে কোনো লেনদেন রেকর্ড করা হয়নি।")
        val netTxt = Fmt.money(kotlin.math.abs(a.net), sym, lang, 0)
        val first = if (a.net >= 0)
            pick(lang, "You saved $netTxt over the last 30 days (income minus expenses).", "গত ৩০ দিনে আপনার $netTxt উদ্বৃত্ত হয়েছে (আয় − ব্যয়)।")
        else
            pick(lang, "Expenses exceeded income by $netTxt over the last 30 days.", "গত ৩০ দিনে ব্যয় আয়ের চেয়ে $netTxt বেশি হয়েছে।")
        val pe = a.prevExpense
        val second = if (pe != null && pe > 0) {
            val ch = (a.expense - pe) / pe * 100.0
            val dir = if (ch >= 0) pick(lang, "higher", "বেশি") else pick(lang, "lower", "কম")
            pick(lang, "Spending is ${Fmt.dec(kotlin.math.abs(ch), lang)}% $dir than the previous 30 days.",
                "খরচ আগের ৩০ দিনের চেয়ে ${Fmt.dec(kotlin.math.abs(ch), lang)}% $dir।")
        } else ""
        return (first + " " + second).trim()
    }
}

// ---------------------------------------------------------------- share analysis text

data class DividendFact(val kind: String, val detail: String?, val announced: LocalDate)

data class NewsFact(val title: String, val date: LocalDate, val source: String)

object ShareAnalysis {
    /**
     * Short analysis built only from supplied facts. Facts and interpretation are separated:
     * sentence 1 = price fact, sentence 2 = dividend/news facts, sentence 3 = cautious reading.
     */
    fun build(
        code: String, ltp: Double?, ycp: Double?, high: Double?, low: Double?,
        dividend: DividendFact?, dividendChecked: Boolean, latestNews: NewsFact?,
        sym: String, lang: String
    ): String {
        if (ltp == null || ltp <= 0.0) {
            return pick(lang, "$code: no current price is available, so a price-based analysis can't be made.",
                "$code: বর্তমান দাম পাওয়া যায়নি, তাই দামভিত্তিক বিশ্লেষণ করা যায়নি।")
        }
        val sb = StringBuilder()
        val p = Fmt.money(ltp, sym, lang)
        if (ycp != null && ycp > 0.0) {
            val ch = (ltp - ycp) / ycp * 100.0
            val dir = when {
                ch > 0.005 -> pick(lang, "up", "বেড়েছে")
                ch < -0.005 -> pick(lang, "down", "কমেছে")
                else -> pick(lang, "unchanged", "অপরিবর্তিত")
            }
            sb.append(pick(lang,
                "Fact: $code last traded at $p, $dir ${Fmt.dec(kotlin.math.abs(ch), lang, 2)}% from the previous close.",
                "তথ্য: $code সর্বশেষ $p দামে লেনদেন হয়েছে, আগের ক্লোজিংয়ের তুলনায় ${Fmt.dec(kotlin.math.abs(ch), lang, 2)}% $dir।"))
            if (high != null && low != null && high > 0 && low > 0) {
                sb.append(pick(lang, " Day range ${Fmt.money(low, sym, lang)}–${Fmt.money(high, sym, lang)}.",
                    " আজকের সীমা ${Fmt.money(low, sym, lang)}–${Fmt.money(high, sym, lang)}।"))
            }
        } else {
            sb.append(pick(lang, "Fact: $code last traded at $p.", "তথ্য: $code সর্বশেষ $p দামে লেনদেন হয়েছে।"))
        }
        sb.append('\n')
        if (dividend != null) {
            val d = dividend.detail ?: dividend.kind
            sb.append(pick(lang, "Fact: a dividend was announced on ${Fmt.date(dividend.announced, lang)} ($d). ",
                "তথ্য: ${Fmt.date(dividend.announced, lang)} তারিখে লভ্যাংশ ঘোষণা হয়েছে ($d)। "))
        } else if (dividendChecked) {
            sb.append(pick(lang, "Fact: no dividend announcement found for this year. ", "তথ্য: এ বছর কোনো লভ্যাংশ ঘোষণা পাওয়া যায়নি। "))
        }
        if (latestNews != null) {
            sb.append(pick(lang, "Latest news (${Fmt.dayMonth(latestNews.date, lang)}, ${latestNews.source}): ${latestNews.title}",
                "সর্বশেষ খবর (${Fmt.dayMonth(latestNews.date, lang)}, ${latestNews.source}): ${latestNews.title}"))
        } else {
            sb.append(pick(lang, "No company news in the last two months.", "গত দুই মাসে কোম্পানি-সংক্রান্ত খবর নেই।"))
        }
        sb.append('\n')
        sb.append(pick(lang, "Auto-summary from available data — not investment advice.",
            "উপলব্ধ তথ্য থেকে স্বয়ংক্রিয় সারসংক্ষেপ — বিনিয়োগ পরামর্শ নয়।"))
        return sb.toString()
    }
}
