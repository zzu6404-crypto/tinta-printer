package com.tinta.printer

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.tinta.printer.databinding.FragmentSettingsBinding
import com.tinta.printer.engine.Engine
import kotlinx.coroutines.launch

class SettingsFragment : Fragment(R.layout.fragment_settings) {

    private var _b: FragmentSettingsBinding? = null
    private val b get() = _b!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentSettingsBinding.bind(view)

        setupLanguage()
        setupPrinter()
        setupDefaults()
        setupConnection()

        b.autoCheck.isChecked = Store.autoCheck(requireContext())
        b.autoCheck.setOnCheckedChangeListener { _, checked ->
            Store.setAutoCheck(requireContext(), checked)
        }

        b.helpRow.setOnClickListener { (requireActivity() as MainActivity).showHelp() }
        b.versionText.text = getString(R.string.settings_version, BuildConfig.VERSION_NAME)
    }

    private fun setupLanguage() {
        when (Lang.current(requireContext())) {
            Lang.ENGLISH -> b.chipEn.isChecked = true
            Lang.ARABIC -> b.chipAr.isChecked = true
            else -> b.chipDe.isChecked = true
        }
        b.langGroup.setOnCheckedStateChangeListener { _, checked ->
            val code = when (checked.firstOrNull()) {
                R.id.chipEn -> Lang.ENGLISH
                R.id.chipAr -> Lang.ARABIC
                else -> Lang.GERMAN
            }
            if (code != Lang.current(requireContext())) {
                Lang.set(requireContext(), code)
                requireActivity().recreate()
            }
        }
    }

    private fun setupPrinter() {
        val context = requireContext()
        val host = Store.host(context)
        if (host == null) {
            b.printerBlock.visibility = View.GONE
            b.noPrinterText.visibility = View.VISIBLE
            return
        }
        b.printerBlock.visibility = View.VISIBLE
        b.noPrinterText.visibility = View.GONE
        b.settingsPrinterName.text = Store.printerName(context) ?: getString(R.string.home_printer_unknown)
        b.settingsPrinterHost.text = host

        b.checkButton.setOnClickListener {
            b.checkButton.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val status = try {
                    Engine.status(host)
                } catch (_: Throwable) {
                    null
                }
                val current = _b ?: return@launch
                current.checkButton.isEnabled = true
                val text = if (status?.reachable == true) R.string.help_printer_ok else R.string.help_printer_fail
                Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
            }
        }

        b.forgetButton.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_forget_title)
                .setMessage(R.string.settings_forget_text)
                .setNegativeButton(R.string.common_cancel, null)
                .setPositiveButton(R.string.settings_forget) { _, _ ->
                    Store.forgetPrinter(requireContext())
                    Toast.makeText(requireContext(), R.string.settings_forgotten, Toast.LENGTH_SHORT).show()
                    (requireActivity() as MainActivity).showConnect()
                }
                .show()
        }
    }

    private fun setupDefaults() {
        when (Store.paper(requireContext())) {
            Paper.LETTER -> b.chipPaperLetter.isChecked = true
            Paper.A5 -> b.chipPaperA5.isChecked = true
            else -> b.chipPaperA4.isChecked = true
        }
        b.paperGroup.setOnCheckedStateChangeListener { _, checked ->
            val paper = when (checked.firstOrNull()) {
                R.id.chipPaperLetter -> Paper.LETTER
                R.id.chipPaperA5 -> Paper.A5
                else -> Paper.A4
            }
            Store.setPaper(requireContext(), paper)
        }

        var copies = Store.copies(requireContext())
        b.settingsCopies.text = copies.toString()
        b.settingsMinus.setOnClickListener {
            copies = (copies - 1).coerceAtLeast(1)
            b.settingsCopies.text = copies.toString()
            Store.setCopies(requireContext(), copies)
        }
        b.settingsPlus.setOnClickListener {
            copies = (copies + 1).coerceAtMost(20)
            b.settingsCopies.text = copies.toString()
            Store.setCopies(requireContext(), copies)
        }
    }

    private fun setupConnection() {
        if (Store.mode(requireContext()) == Store.MODE_DIRECT) b.chipDirect.isChecked = true else b.chipLan.isChecked = true
        b.connNote.text = getString(
            if (b.chipDirect.isChecked) R.string.settings_conn_note_direct else R.string.settings_conn_note_lan,
        )
        b.connGroup.setOnCheckedStateChangeListener { _, checked ->
            val direct = checked.firstOrNull() == R.id.chipDirect
            Store.setMode(requireContext(), if (direct) Store.MODE_DIRECT else Store.MODE_LAN)
            b.connNote.text = getString(
                if (direct) R.string.settings_conn_note_direct else R.string.settings_conn_note_lan,
            )
        }

        b.openWifiButton.setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Throwable) {
                Toast.makeText(requireContext(), R.string.scan_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
