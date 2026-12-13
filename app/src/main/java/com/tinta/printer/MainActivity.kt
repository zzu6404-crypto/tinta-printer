package com.tinta.printer

import android.content.Context
import android.content.res.ColorStateList
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import com.tinta.printer.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private var currentTab = 0

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Lang.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.tabStart.setOnClickListener { openTab(0) }
        b.tabPrint.setOnClickListener { openTab(1) }
        b.tabScan.setOnClickListener { openTab(2) }
        b.tabSettings.setOnClickListener { openTab(3) }

        val startTab = savedInstanceState?.getInt(KEY_TAB, 0) ?: 0
        openTab(startTab.coerceIn(0, 3), force = true)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(KEY_TAB, currentTab)
        super.onSaveInstanceState(outState)
    }

    fun openTab(index: Int, force: Boolean = false) {
        if (!force && index == currentTab && supportFragmentManager.backStackEntryCount == 0) return
        currentTab = index
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        val fragment: Fragment = when (index) {
            1 -> PrintFragment()
            2 -> ScanFragment()
            3 -> SettingsFragment()
            else -> if (Store.host(this) == null) ConnectFragment() else HomeFragment()
        }
        supportFragmentManager.beginTransaction()
            .replace(R.id.content, fragment)
            .commit()
        paintTabs(index)
    }

    fun showConnect() {
        currentTab = 0
        supportFragmentManager.popBackStack(null, FragmentManager.POP_BACK_STACK_INCLUSIVE)
        supportFragmentManager.beginTransaction()
            .replace(R.id.content, ConnectFragment())
            .commit()
        paintTabs(0)
    }

    fun showHelp() {
        supportFragmentManager.beginTransaction()
            .replace(R.id.content, HelpFragment())
            .addToBackStack("help")
            .commit()
    }

    override fun onBackPressed() {
        if (supportFragmentManager.backStackEntryCount > 0) {
            supportFragmentManager.popBackStack()
            return
        }
        if (currentTab != 0) {
            openTab(0)
            return
        }
        super.onBackPressed()
    }

    private fun paintTabs(selected: Int) {
        val active = ContextCompat.getColor(this, R.color.clay)
        val idle = ContextCompat.getColor(this, R.color.ink_faint)
        paint(b.tabStartIcon, b.tabStartLabel, selected == 0, active, idle)
        paint(b.tabPrintIcon, b.tabPrintLabel, selected == 1, active, idle)
        paint(b.tabScanIcon, b.tabScanLabel, selected == 2, active, idle)
        paint(b.tabSettingsIcon, b.tabSettingsLabel, selected == 3, active, idle)
    }

    private fun paint(
        icon: android.widget.ImageView,
        label: android.widget.TextView,
        selected: Boolean,
        active: Int,
        idle: Int,
    ) {
        val color = if (selected) active else idle
        icon.imageTintList = ColorStateList.valueOf(color)
        label.setTextColor(color)
    }

    private companion object {
        const val KEY_TAB = "tab"
    }
}
