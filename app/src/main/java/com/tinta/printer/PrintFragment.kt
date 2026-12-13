package com.tinta.printer

import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.tinta.printer.databinding.FragmentPrintBinding
import com.tinta.printer.engine.Engine
import com.tinta.printer.engine.PdfBuilder
import com.tinta.printer.engine.PrintResult
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class PrintFragment : Fragment(R.layout.fragment_print) {

    private var _b: FragmentPrintBinding? = null
    private val b get() = _b!!

    private val images = ArrayList<Uri>()
    private var pdfUri: Uri? = null
    private var pdfLabel: String = ""
    private var pdfSize: Long = 0L
    private var busy = false

    private val pickImages = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isEmpty()) return@registerForActivityResult
        images.clear()
        images.addAll(uris.take(MAX_IMAGES))
        renderImages()
    }

    private val pickPdf = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@registerForActivityResult
        pdfUri = uri
        readPdfMeta(uri)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentPrintBinding.bind(view)

        when (pendingMode) {
            MODE_PDF -> b.chipPdf.isChecked = true
            else -> b.chipPhotos.isChecked = true
        }
        pendingMode = null
        updateMode()

        b.modeGroup.setOnCheckedStateChangeListener { _, _ -> updateMode() }
        b.pickPhotos.setOnClickListener { pickImages.launch("image/*") }
        b.pickPdf.setOnClickListener { pickPdf.launch("application/pdf") }

        setupOptions()
        b.printButton.setOnClickListener { startPrint() }

        if (Store.host(requireContext()) == null) {
            Toast.makeText(requireContext(), R.string.print_need_printer, Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateMode() {
        val binding = _b ?: return
        val pdf = binding.chipPdf.isChecked
        binding.photosCard.visibility = if (pdf) View.GONE else View.VISIBLE
        binding.pdfCard.visibility = if (pdf) View.VISIBLE else View.GONE
        binding.marginGroup.visibility = if (pdf) View.GONE else View.VISIBLE
    }

    private fun setupOptions() {
        val paper = Store.paper(requireContext())
        when (paper) {
            Paper.LETTER -> b.chipLetter.isChecked = true
            Paper.A5 -> b.chipA5.isChecked = true
            else -> b.chipA4.isChecked = true
        }
        b.paperGroup.setOnCheckedStateChangeListener { _, _ -> }

        val margin = Store.margin(requireContext())
        when {
            margin >= 20 -> b.chipMargin20.isChecked = true
            margin <= 0 -> b.chipMargin0.isChecked = true
            else -> b.chipMargin10.isChecked = true
        }

        var copies = Store.copies(requireContext())
        b.copiesValue.text = copies.toString()
        b.buttonMinus.setOnClickListener {
            copies = (copies - 1).coerceAtLeast(1)
            b.copiesValue.text = copies.toString()
        }
        b.buttonPlus.setOnClickListener {
            copies = (copies + 1).coerceAtMost(MAX_COPIES)
            b.copiesValue.text = copies.toString()
        }
    }

    private fun renderImages() {
        val binding = _b ?: return
        binding.thumbs.removeAllViews()
        if (images.isEmpty()) {
            binding.selectedCount.text = getString(R.string.print_no_file)
            return
        }
        binding.selectedCount.text = getString(R.string.print_selected_count, images.size)

        for (uri in images.take(10)) {
            val image = ImageView(requireContext()).apply {
                layoutParams = LinearLayout.LayoutParams(dp(62), dp(62)).apply {
                    marginEnd = dp(8)
                }
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundResource(R.drawable.bg_thumb)
                contentDescription = getString(R.string.cd_thumb)
            }
            binding.thumbs.addView(image)
            viewLifecycleOwner.lifecycleScope.launch {
                val bitmap = withContext(Dispatchers.IO) { thumbnail(uri) }
                if (bitmap != null) image.setImageBitmap(bitmap)
            }
        }
    }

    private fun thumbnail(uri: Uri): android.graphics.Bitmap? {
        return try {
            val resolver = requireContext().contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > 160 || bounds.outHeight / sample > 160) sample *= 2
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        } catch (_: Throwable) {
            null
        }
    }

    private fun readPdfMeta(uri: Uri) {
        var name = "PDF"
        var size = 0L
        try {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIndex >= 0) name = cursor.getString(nameIndex) ?: name
                    if (sizeIndex >= 0) size = cursor.getLong(sizeIndex)
                }
            }
        } catch (_: Throwable) {
            // keep defaults
        }
        pdfLabel = name
        pdfSize = size
        b.pdfName.text = getString(R.string.print_file_info, name, sizeText(size))
    }

    private fun sizeText(bytes: Long): String =
        if (bytes <= 0) getString(R.string.common_unknown)
        else String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)

    private fun startPrint() {
        if (busy) return
        val binding = _b ?: return
        val context = requireContext()
        val host = Store.host(context)
        if (host == null) {
            toast(getString(R.string.print_need_printer))
            return
        }
        val isPdf = binding.chipPdf.isChecked
        val chosenPdf = pdfUri
        if (isPdf && chosenPdf == null) {
            toast(getString(R.string.print_need_file))
            return
        }
        if (!isPdf && images.isEmpty()) {
            toast(getString(R.string.print_need_file))
            return
        }

        val paper = when {
            binding.chipLetter.isChecked -> Paper.LETTER
            binding.chipA5.isChecked -> Paper.A5
            else -> Paper.A4
        }
        val margin = when {
            binding.chipMargin20.isChecked -> 20
            binding.chipMargin0.isChecked -> 0
            else -> 10
        }
        val copies = binding.copiesValue.text?.toString()?.toIntOrNull()?.coerceIn(1, MAX_COPIES) ?: 1
        val label = if (isPdf) pdfLabel else getString(R.string.print_selected_count, images.size)

        Store.setPaper(context, paper)
        Store.setMargin(context, margin)
        Store.setCopies(context, copies)

        setBusy(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val bytes = withContext(Dispatchers.IO) {
                if (isPdf) readPdfBytes(chosenPdf!!) else PdfBuilder.imagesToPdf(
                    context,
                    images.toList(),
                    Paper.page(paper),
                    margin.toFloat(),
                )
            }
            if (bytes.isEmpty()) {
                finishWith(PrintResult.Failure(getString(R.string.print_need_file)), label)
                return@launch
            }
            if (isPdf && bytes.size > MAX_PDF_BYTES) {
                finishWith(PrintResult.Failure(getString(R.string.print_pdf_too_big)), label)
                return@launch
            }
            val result = try {
                Engine.printPdf(host, bytes, label, copies, Paper.keyword(paper))
            } catch (t: Throwable) {
                PrintResult.Failure(getString(R.string.print_failed), t.message)
            }
            finishWith(result, label)
        }
    }

    private fun readPdfBytes(uri: Uri): ByteArray {
        return try {
            val resolver = requireContext().contentResolver
            resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_PDF_BYTES) return ByteArray(0)
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            } ?: ByteArray(0)
        } catch (_: Throwable) {
            ByteArray(0)
        }
    }

    private fun finishWith(result: PrintResult, label: String) {
        val binding = _b ?: return
        if (!isAdded) return
        setBusy(false)
        Store.addJob(requireContext(), label, result is PrintResult.Success)
        binding.resultCard.visibility = View.VISIBLE
        when (result) {
            is PrintResult.Success -> {
                binding.resultTitle.text = getString(R.string.print_result_title)
                binding.resultTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.ok))
                val via = when (result.via) {
                    "ipp" -> getString(R.string.print_via_ipp)
                    "raw 9100" -> getString(R.string.print_via_raw)
                    else -> result.via
                }
                val job = result.jobId?.let { " · Job $it" }.orEmpty()
                binding.resultDetail.text = getString(R.string.print_via, via) + job
            }
            is PrintResult.Failure -> {
                binding.resultTitle.text = getString(R.string.print_failed)
                binding.resultTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.error))
                binding.resultDetail.text = listOfNotNull(result.message, result.detail).joinToString(" · ")
            }
        }
    }

    private fun setBusy(value: Boolean) {
        busy = value
        val binding = _b ?: return
        binding.printButton.isEnabled = !value
        binding.printButton.alpha = if (value) 0.6f else 1f
        binding.progressRow.visibility = if (value) View.VISIBLE else View.GONE
        if (value) binding.resultCard.visibility = View.GONE
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    private fun dp(value: Int): Int = (resources.displayMetrics.density * value).toInt()

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    companion object {
        const val MODE_PHOTOS = "photos"
        const val MODE_PDF = "pdf"

        var pendingMode: String? = null

        private const val MAX_IMAGES = 20
        private const val MAX_COPIES = 20
        private const val MAX_PDF_BYTES = 25 * 1024 * 1024
    }
}
