package com.tinta.printer

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.tinta.printer.databinding.FragmentHomeBinding
import com.tinta.printer.engine.Engine
import com.tinta.printer.engine.PrinterStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

class HomeFragment : Fragment(R.layout.fragment_home) {

    private var _b: FragmentHomeBinding? = null
    private val b get() = _b!!

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentHomeBinding.bind(view)

        val host = Store.host(requireContext())
        if (host == null) {
            (requireActivity() as MainActivity).openTab(0, force = true)
            return
        }

        b.statusName.text = Store.printerName(requireContext()) ?: getString(R.string.home_printer_unknown)
        b.statusHost.text = host
        renderMode()
        renderJobs()

        b.refreshButton.setOnClickListener { loadStatus(host) }
        b.changeButton.setOnClickListener { (requireActivity() as MainActivity).showConnect() }
        b.photoTile.setOnClickListener {
            PrintFragment.pendingMode = PrintFragment.MODE_PHOTOS
            (requireActivity() as MainActivity).openTab(1)
        }
        b.docTile.setOnClickListener {
            PrintFragment.pendingMode = PrintFragment.MODE_PDF
            (requireActivity() as MainActivity).openTab(1)
        }
        b.scanTile.setOnClickListener { (requireActivity() as MainActivity).openTab(2) }
        b.helpTile.setOnClickListener { (requireActivity() as MainActivity).showHelp() }

        if (Store.autoCheck(requireContext())) {
            loadStatus(host)
        } else {
            b.statusState.text = getString(R.string.home_state_unknown)
        }
    }

    private fun loadStatus(host: String) {
        val binding = _b ?: return
        binding.statusState.text = getString(R.string.home_checking)
        binding.statusState.setTextColor(ContextCompat.getColor(requireContext(), R.color.ink_soft))

        viewLifecycleOwner.lifecycleScope.launch {
            val status = try {
                Engine.status(host)
            } catch (_: Throwable) {
                PrinterStatus(reachable = false)
            }
            val current = _b ?: return@launch
            renderStatus(current, status)
        }
    }

    private fun renderStatus(binding: FragmentHomeBinding, status: PrinterStatus) {
        if (!isAdded) return
        val context = binding.root.context
        status.tonerPercent?.let {
            binding.tonerValue.text = "$it %"
            binding.tonerBar.progress = it
        } ?: run {
            binding.tonerValue.text = getString(R.string.home_toner_unknown)
            binding.tonerBar.progress = 0
        }

        if (status.reachable) {
            binding.statusDot.setBackgroundResource(R.drawable.bg_dot_ok)
            binding.statusState.text = stateLabel(status.state)
            binding.statusState.setTextColor(ContextCompat.getColor(context, R.color.ok))
            binding.pagesValue.text = status.pageCount?.toString() ?: getString(R.string.common_unknown)
        } else {
            binding.statusDot.setBackgroundResource(R.drawable.bg_dot_off)
            binding.statusState.text = getString(R.string.home_offline)
            binding.statusState.setTextColor(ContextCompat.getColor(context, R.color.error))
            binding.pagesValue.text = getString(R.string.common_unknown)
        }

        status.displayName?.takeIf { it.isNotBlank() }?.let {
            if (Store.printerName(requireContext()) == null) binding.statusName.text = it
        }

        val reasons = status.stateReasons.take(2)
        if (reasons.isEmpty()) {
            binding.reasonsText.visibility = View.GONE
        } else {
            binding.reasonsText.visibility = View.VISIBLE
            binding.reasonsText.text = getString(R.string.home_reasons) + ": " + reasons.joinToString(", ")
        }

        binding.lastCheck.text = getString(
            R.string.home_last_check,
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()),
        )
    }

    private fun stateLabel(state: String?): String = when (state?.lowercase(Locale.ROOT)) {
        "idle" -> getString(R.string.home_state_idle)
        "processing" -> getString(R.string.home_state_processing)
        "stopped" -> getString(R.string.home_state_stopped)
        else -> getString(R.string.home_state_unknown)
    }

    private fun renderMode() {
        val direct = Store.mode(requireContext()) == Store.MODE_DIRECT
        b.modeBadge.text = getString(if (direct) R.string.mode_badge_direct else R.string.mode_badge_lan)
        b.noticeTitle.text = getString(if (direct) R.string.home_direct_notice_title else R.string.home_notice_title)
        b.noticeText.text = getString(if (direct) R.string.home_direct_notice_text else R.string.home_notice_text)
        b.modeBadge.setTextColor(
            ContextCompat.getColor(
                requireContext(),
                if (direct) R.color.warn else R.color.olive,
            ),
        )
    }

    private fun renderJobs() {
        val binding = _b ?: return
        val jobs = Store.jobs(requireContext())
        binding.jobsContainer.removeAllViews()
        binding.jobsEmpty.visibility = if (jobs.isEmpty()) View.VISIBLE else View.GONE

        val format = SimpleDateFormat("HH:mm", Locale.getDefault())
        for (job in jobs) {
            val row = TextView(requireContext()).apply {
                val label = if (job.label.isBlank()) getString(R.string.print_job_name) else job.label
                text = getString(
                    if (job.ok) R.string.job_line_ok else R.string.job_line_fail,
                    format.format(Date(job.time)) + " · " + label,
                )
                textSize = 13f
                setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (job.ok) R.color.ink_soft else R.color.error,
                    ),
                )
                setPadding(0, dp(6), 0, dp(6))
            }
            binding.jobsContainer.addView(row)
        }
    }

    private fun dp(value: Int): Int = (resources.displayMetrics.density * value).toInt()

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
