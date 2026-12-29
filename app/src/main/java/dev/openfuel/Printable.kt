package dev.openfuel

import java.io.OutputStream
import java.io.ByteArrayOutputStream

// Standard PDF fonts and positioned text keep exported tables searchable on all API levels.
fun DeepReport.pdf(other:DeepReport,out:OutputStream) {
    val pages=mutableListOf<StringBuilder>()
    val ink="0.12 0.10 0.19"
    val purple="0.32 0.18 0.61"
    fun box(x:Int,top:Int,w:Int,h:Int,c:String) {
        pages.last().append("$c rg $x ${842-top-h} $w $h re f\n")
    }
    fun text(s:String,x:Int,y:Int,size:Int=10,bold:Boolean=false,color:String=ink) {
        val safe=s.map {ch -> when(ch){'–','—'->'-'; 'µ'->'u'; '·'->'|';in ' '..'~'->ch;else->'?' } }
            .joinToString("").replace("\\","\\\\").replace("(","\\(").replace(")","\\)")
        pages.last().append("BT /F${if(bold)2 else 1} $size Tf $color rg $x ${842-y} Td ($safe) Tj ET\n")
    }
    var y=0
    fun newPage() {
        pages.add(StringBuilder())
        box(32,28,531,70,"0.90 0.86 1")
        text("$APP_NAME    /    Progress",49,60,20,true)
        text(span.label()+"   /   "+scopeLabel(),49,82,10)
        text("PAGE  "+pages.size,490,61,10,true,purple)
        text("$APP_NAME   /   Private diary report",40,815,9,false,purple)
        y=121
    }
    fun fit(height:Int){if(y+height>788)newPage()}
    fun heading(label:String) {
        fit(55);text(label,40,y,14,true,purple);y+=22
    }
    fun line(s:String) {
        fit(17);text(s,40,y,10);y+=17
    }
    fun row(labels:List<String>,x:List<Int>,header:Boolean=false,shade:Boolean=false) {
        if(header || shade)box(33,y-12,529,17,if(header)"0.92 0.90 0.98" else "0.97 0.96 0.99")
        labels.forEachIndexed {i,v -> text(v,x[i],y,9,header,if(header)purple else ink)}
        y+=17
    }
    newPage()
    heading("Daily averages")
    line("Selected   /   "+span.label()+"   /   "+food.size+" of "+span.size+" food days included")
    line("Comparison   /   "+other.span.label()+"   /   "+other.food.size+" of "+other.span.size+" food days included")
    line("Each average uses its own recorded days. Missing and partial core macros are excluded.")
    line("Water, weight, body and supplement readings are independent of the food filter.")
    if(extras.isNotEmpty())line("Optional nutrients use recorded amounts only. Some foods may have missing values.")
    if(b.gym.supplements)line("Supplements use mean daily completion on scheduled days through today.")
    line("Change is in units when the baseline is below one display increment. A dash means unavailable.")
    y+=10
    val columns=listOf(40,176,269,310,399,442)
    fun averageHeader(){row(listOf("Metric","Current","Days","Comparison","Days","Change"),columns,true)}
    averageHeader()
    compare(other).forEachIndexed {i,m->
        if(y>771){newPage();averageHeader()}
        val t=m.trace
        row(listOf(t.label+" ("+t.unit+")",m.now.pretty(precision=t.digits),m.count.toString(),
            m.then.pretty(precision=t.digits),m.priorCount.toString(),t.changeLabel(m.now,m.then)),columns,shade=i%2==1)
    }
    y+=12
    val notes=insights(other)
    if(notes.isNotEmpty())heading("Highlights")
    notes.forEach {line(it)}
    days.mapNotNull {it.phase}.distinct().forEach {label->
        val segment=days.filter {it.phase==label}
        line(label+"    "+segment.count {it.n!=null}+" food days    "+segment.mapNotNull {it.n?.kcal}.mean().pretty(" kcal/day"))
    }
    val dates=days.filter {it.n!=null || it.water!=null || it.weight!=null}
    if(dates.isNotEmpty()) {
        y+=12
        val positions=listOf(40,125,190,270,342,403,484)
        fun dailyHeader(){
            heading("Selected days   /   Raw readings")
            row(listOf("Date","kcal","Protein g","Carbs g","Fat g","Water ml","Weight kg"),positions,true)
        }
        if(y>700)newPage()
        dailyHeader()
        for((i,d) in dates.withIndex()) {
            if(y>771){newPage();dailyHeader()}
            row(listOf(d.date.toString())+List(6){j->
                if(j in 1..3)d.n?.amountText(j)?.replace("≥",">=") ?: "—"
                else d.field(j).pretty(precision=coreMeasures[j].digits)
            },positions,shade=i%2==1)
        }
    }
    val pdf=ByteArrayOutputStream()
    fun put(s:String){pdf.write(s.toByteArray(Charsets.US_ASCII))}
    val offsets=mutableListOf<Int>()
    fun obj(s:String){offsets+=pdf.size();put("${offsets.size} 0 obj\n$s\nendobj\n")}
    put("%PDF-1.4\n")
    obj("<< /Type /Catalog /Pages 2 0 R >>")
    val kids=pages.indices.joinToString(" ") {"${5+2*it} 0 R"}
    obj("<< /Type /Pages /Kids [$kids] /Count ${pages.size} >>")
    for(font in listOf("Helvetica","Helvetica-Bold"))obj("<< /Type /Font /Subtype /Type1 /BaseFont /$font >>")
    pages.forEachIndexed {i,commands->
        obj("<< /Type /Page /MediaBox [0 0 595 842] /Parent 2 0 R /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents ${6+i*2} 0 R >>")
        obj("<< /Length ${commands.length} >>\nstream\n${commands}endstream")
    }
    val xref=pdf.size()
    put("xref\n0 ${offsets.size+1}\n0000000000 65535 f \n")
    offsets.forEach {put(it.toString().padStart(10,'0')+" 00000 n \n")}
    put("trailer\n<< /Root 1 0 R /Size ${offsets.size+1} >>\nstartxref\n$xref\n%%EOF\n")
    pdf.writeTo(out)
}
