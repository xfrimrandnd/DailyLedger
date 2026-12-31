package com.dailyledger.app.ui.components

import androidx.annotation.StringRes
import com.dailyledger.app.R

/** Translated names for built-in accounts and categories, keyed by the value stored in the database. */
@StringRes
fun presetLabel(key: String?): Int? = when (key) {
    "cash" -> R.string.account_cash
    "dbbl" -> R.string.bank_dbbl
    "brac" -> R.string.bank_brac
    "city" -> R.string.bank_city
    "ebl" -> R.string.bank_ebl
    "salary" -> R.string.cat_salary
    "freelancing" -> R.string.cat_freelancing
    "adobe_stock" -> R.string.cat_adobe_stock
    "shutterstock" -> R.string.cat_shutterstock
    "stock_photography" -> R.string.cat_stock_photography
    "business" -> R.string.cat_business
    "bonus" -> R.string.cat_bonus
    "investment" -> R.string.cat_investment
    "other_income" -> R.string.cat_other_income
    "food" -> R.string.cat_food
    "groceries" -> R.string.cat_groceries
    "shopping" -> R.string.cat_shopping
    "transportation" -> R.string.cat_transportation
    "rent" -> R.string.cat_rent
    "electricity" -> R.string.cat_electricity
    "internet" -> R.string.cat_internet
    "mobile_recharge" -> R.string.cat_mobile_recharge
    "medical" -> R.string.cat_medical
    "entertainment" -> R.string.cat_entertainment
    "travel" -> R.string.cat_travel
    "education" -> R.string.cat_education
    "family" -> R.string.cat_family
    "household" -> R.string.cat_household
    "subscriptions" -> R.string.cat_subscriptions
    "interest_fees" -> R.string.cat_interest_fees
    "other_expense" -> R.string.cat_other_expense
    else -> null
}
