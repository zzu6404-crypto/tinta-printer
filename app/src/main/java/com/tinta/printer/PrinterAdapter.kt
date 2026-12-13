package com.tinta.printer

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.tinta.printer.databinding.ItemPrinterBinding
import com.tinta.printer.engine.PrinterInfo

class PrinterAdapter(
    private var items: List<PrinterInfo>,
    private val onClick: (PrinterInfo) -> Unit,
) : RecyclerView.Adapter<PrinterAdapter.Holder>() {

    class Holder(val binding: ItemPrinterBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemPrinterBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return Holder(binding)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val printer = items[position]
        holder.binding.printerName.text = printer.name
        holder.binding.printerHost.text = printer.host
        holder.binding.root.setOnClickListener { onClick(printer) }
    }

    fun submit(list: List<PrinterInfo>) {
        items = list
        notifyDataSetChanged()
    }
}
