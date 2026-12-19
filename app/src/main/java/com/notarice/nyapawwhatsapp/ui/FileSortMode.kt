package com.notarice.nyapawwhatsapp.ui

import androidx.annotation.StringRes
import com.notarice.nyapawwhatsapp.R

/** The two file ordering choices inside a category. Both sort descending. */
enum class FileSortMode(@StringRes val labelRes: Int) {
    DATE(R.string.sort_date),
    SIZE(R.string.sort_size),
}
