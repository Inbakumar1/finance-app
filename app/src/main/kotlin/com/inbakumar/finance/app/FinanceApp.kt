package com.inbakumar.finance.app

import android.app.Application
import com.inbakumar.finance.app.data.FinanceRepository

class FinanceApp : Application() {
    val repository: FinanceRepository by lazy { FinanceRepository(this) }
}
