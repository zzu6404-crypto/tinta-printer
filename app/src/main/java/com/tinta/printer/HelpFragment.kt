package com.tinta.printer

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.tinta.printer.databinding.FragmentHelpBinding
import com.tinta.printer.engine.Engine
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HelpFragment : Fragment(R.layout.fragment_help) {

    private var _b: FragmentHelpBinding? = null
    private val b get() = _b!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentHelpBinding.bind(view)

        b.backButton.setOnClickListener { parentFragmentManager.popBackStack() }

        b.testInternet.setOnClickListener {
            b.testInternet.isEnabled = false
            b.internetResult.text = getString(R.string.help_checking)
            viewLifecycleOwner.lifecycleScope.launch {
                val ok = internetWorks()
                val current = _b ?: return@launch
                current.testInternet.isEnabled = true
                current.internetResult.text = getString(
                    if (ok) R.string.help_internet_ok else R.string.help_internet_fail,
                )
            }
        }

        b.testPrinter.setOnClickListener {
            val host = Store.host(requireContext())
            if (host == null) {
                Toast.makeText(requireContext(), R.string.print_need_printer, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            b.testPrinter.isEnabled = false
            b.printerResult.text = getString(R.string.help_checking)
            viewLifecycleOwner.lifecycleScope.launch {
                val reachable = try {
                    Engine.status(host).reachable
                } catch (_: Throwable) {
                    false
                }
                val current = _b ?: return@launch
                current.testPrinter.isEnabled = true
                current.printerResult.text = getString(
                    if (reachable) R.string.help_printer_ok else R.string.help_printer_fail,
                )
            }
        }

        b.testPorts.setOnClickListener {
            val host = Store.host(requireContext())
            if (host == null) {
                Toast.makeText(requireContext(), R.string.print_need_printer, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            b.testPorts.isEnabled = false
            b.portsResult.text = getString(R.string.help_checking)
            viewLifecycleOwner.lifecycleScope.launch {
                val lines = withContext(Dispatchers.IO) {
                    listOf(631, 9100, 80).map { port ->
                        val open = Engine.ping(host, port, 900)
                        getString(if (open) R.string.help_ports_ok else R.string.help_ports_fail, port)
                    }
                }
                val current = _b ?: return@launch
                current.testPorts.isEnabled = true
                current.portsResult.text = lines.joinToString("\n")
            }
        }

        b.ewsButton.setOnClickListener {
            val host = Store.host(requireContext())
            if (host == null) {
                Toast.makeText(requireContext(), R.string.print_need_printer, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("http://$host/")))
            } catch (_: Throwable) {
                Toast.makeText(requireContext(), R.string.scan_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private suspend fun internetWorks(): Boolean = withContext(Dispatchers.IO) {
        try {
            val address = InetAddress.getByName("example.com")
            Socket().use { socket ->
                socket.connect(InetSocketAddress(address, 443), 4000)
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
