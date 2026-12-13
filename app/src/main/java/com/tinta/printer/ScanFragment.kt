package com.tinta.printer

import android.content.ContentValues
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.View
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.tinta.printer.databinding.FragmentScanBinding
import com.tinta.printer.engine.Engine
import java.io.File
import kotlinx.coroutines.launch

class ScanFragment : Fragment(R.layout.fragment_scan) {

    private var _b: FragmentScanBinding? = null
    private val b get() = _b!!

    private var jpeg: ByteArray? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentScanBinding.bind(view)

        b.scanButton.setOnClickListener { scan() }
        b.saveButton.setOnClickListener { save() }
        b.shareButton.setOnClickListener { share() }
    }

    private fun scan() {
        val binding = _b ?: return
        val host = Store.host(requireContext())
        if (host == null) {
            toast(getString(R.string.print_need_printer))
            return
        }
        binding.scanButton.isEnabled = false
        binding.scanProgress.visibility = View.VISIBLE
        binding.unsupportedCard.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            val data = try {
                Engine.scanToJpeg(host, 200, true)
            } catch (_: Throwable) {
                null
            }
            val current = _b ?: return@launch
            current.scanButton.isEnabled = true
            current.scanProgress.visibility = View.GONE

            if (data == null || data.isEmpty()) {
                current.unsupportedCard.visibility = View.VISIBLE
                return@launch
            }
            val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
            if (bitmap == null) {
                current.unsupportedCard.visibility = View.VISIBLE
                return@launch
            }
            jpeg = data
            current.previewImage.setImageBitmap(bitmap)
            current.previewCard.visibility = View.VISIBLE
        }
    }

    private fun save() {
        val data = jpeg ?: return
        val name = "tinta-scan-${System.currentTimeMillis()}.jpg"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Tinta")
                }
                val uri = requireContext().contentResolver
                    .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                if (uri == null) {
                    toast(getString(R.string.scan_failed))
                    return
                }
                requireContext().contentResolver.openOutputStream(uri)?.use { it.write(data) }
                toast(getString(R.string.scan_saved))
            } else {
                val dir = requireContext().getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: requireContext().cacheDir
                val file = File(dir, name)
                file.writeBytes(data)
                toast(getString(R.string.scan_saved) + " " + file.absolutePath)
            }
        } catch (_: Throwable) {
            toast(getString(R.string.scan_failed))
        }
    }

    private fun share() {
        val data = jpeg ?: return
        try {
            val file = File(requireContext().cacheDir, "tinta-scan.jpg")
            file.writeBytes(data)
            val uri = FileProvider.getUriForFile(
                requireContext(),
                requireContext().packageName + ".files",
                file,
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/jpeg"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, getString(R.string.scan_share)))
        } catch (_: Throwable) {
            toast(getString(R.string.scan_failed))
        }
    }

    private fun toast(text: String) {
        Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }
}
