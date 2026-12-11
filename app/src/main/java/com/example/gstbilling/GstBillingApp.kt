package com.example.gstbilling

import android.app.Application
import com.example.gstbilling.data.db.AppDatabase
import com.example.gstbilling.data.repository.BillingRepository

class GstBillingApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: BillingRepository by lazy { BillingRepository(this, database.billingDao()) }
}
