package com.tinta.printer

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.tinta.printer.databinding.FragmentConnectBinding
import com.tinta.printer.engine.Engine
import com.tinta.printer.engine.PrinterInfo
import kotlinx.coroutines.launch

class ConnectFragment : Fragment(R.layout.fragment_connect) {

    private var _b: FragmentConnectBinding? = null
    private val b get() = _b!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentConnectBinding.bind(view)

        Store.host(requireContext())?.let { b.hostInput.setText(it) }

        b.searchButton.setOnClickListener { search() }
        b.connectButton.setOnClickListener { connectManual() }
        b.helpButton.setOnClickListener { (requireActivity() as MainActivity).showHelp() }
    }

    private fun search() {
        val binding = _b ?: return
        binding.searchButton.isEnabled = false
        binding.searchProgress.visibility = View.VISIBLE
        binding.resultsCard.visibility = View.VISIBLE
        binding.emptyText.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            val found = try {
                Engine.discover(requireContext())
            } catch (_: Throwable) {
                emptyList()
            }
            val current = _b ?: return@launch
            current.searchButton.isEnabled = true
            current.searchProgress.visibility = View.GONE
            current.resultsCard.visibility = View.VISIBLE

            if (found.isEmpty()) {
                current.emptyText.visibility = View.VISIBLE
                current.resultsList.adapter = null
                return@launch
            }
            if (found.size == 1) {
                save(found.first())
                return@launch
            }
            current.emptyText.visibility = View.GONE
            current.resultsList.layoutManager = LinearLayoutManager(requireContext())
            current.resultsList.adapter = PrinterAdapter(found) { save(it) }
        }
    }

    private fun connectManual() {
        val binding = _b ?: return
        val host = normalize(binding.hostInput.text?.toString().orEmpty())
        if (host.isBlank()) {
            toast(getString(R.string.connect_need_host))
            return
        }
        binding.connectButton.isEnabled = false
        binding.searchProgress.visibility = View.VISIBLE

        viewLifecycleOwner.lifecycleScope.launch {
            val info = try {
                Engine.probe(host)
            } catch (_: Throwable) {
                null
            }
            val current = _b ?: return@launch
            current.connectButton.isEnabled = true
            current.searchProgress.visibility = View.GONE
            if (info == null) {
                toast(getString(R.string.connect_probe_failed))
            } else {
                save(info)
            }
        }
    }

    private fun save(printer: PrinterInfo) {
        if (!isAdded) return
        Store.setPrinter(requireContext(), printer.host, printer.name)
        toast(getString(R.string.connect_saved))
        (requireActivity() as MainActivity).openTab(0, force = true)
    }

    private fun normalize(raw: String): String {
        var value = raw.trim()
        value = value.removePrefix("http://").removePrefix("https://")
        value = value.substringBefore('/').substringBefore('?')
        value = value.substringBefore(':')
        return value.trim()
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
