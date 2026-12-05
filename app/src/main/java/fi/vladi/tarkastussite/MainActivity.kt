package fi.vladi.tarkastussite

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.WindowInsets
import android.widget.*
import fi.vladi.tarkastussite.data.*
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var dao: SiteDao
    private lateinit var root: LinearLayout
    private lateinit var body: LinearLayout
    private var screen = 0
    private var clients = emptyList<Client>()
    private var projects = emptyList<Project>()
    private var diary = emptyList<DiaryEntry>()
    private var ready = false
    private var busy = false
    private var savingDialog: AlertDialog? = null
    private var diaryProjectId: String? = null
    private val prefs by lazy { getSharedPreferences("site_settings", MODE_PRIVATE) }
    private var language = "en"
    private fun t(key: Int) = Labels.text(language, key)
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    private fun background(color: Int, radius: Int = 12) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun label(value: String, size: Float = 16f) = TextView(this).apply { text = value; textSize = size; setTextColor(Color.rgb(28,48,44)); setPadding(dp(4),dp(6),dp(4),dp(6)) }
    private fun button(value: String, action: () -> Unit) = Button(this).apply { text = value; isAllCaps = false; setOnClickListener { if (!busy) action() } }
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        language = prefs.getString("ui_language", "en") ?: "en"
        screen = state?.getInt("screen") ?: 0
        diaryProjectId = state?.getString("diaryProjectId")
        dao = SiteDatabase.get(this).dao()
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.rgb(241,245,243)) }
        root.setOnApplyWindowInsetsListener { view, insets ->
            @Suppress("DEPRECATION")
            view.setPadding(insets.systemWindowInsetLeft + dp(12), insets.systemWindowInsetTop + dp(8), insets.systemWindowInsetRight + dp(12), insets.systemWindowInsetBottom + dp(8))
            insets
        }
        setContentView(root)
        root.requestApplyInsets()
        render()
        refresh()
    }
    override fun onSaveInstanceState(outState: Bundle) { outState.putInt("screen", screen); outState.putString("diaryProjectId", diaryProjectId); super.onSaveInstanceState(outState) }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
    private fun refresh(write: (() -> Unit)? = null) {
        if (busy) return
        busy = true
        worker.execute {
            val result = runCatching { write?.invoke(); Triple(dao.clients(), dao.projects(), dao.diary()) }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                busy = false
                result.onSuccess { (c,p,d) ->
                    clients=c; projects=p; diary=d; ready=true
                    savingDialog?.dismiss()
                }.onFailure {
                    savingDialog?.let { dialog ->
                        dialog.setCancelable(true)
                        dialog.setCanceledOnTouchOutside(true)
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = true
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = true
                    }
                    Toast.makeText(this,t(18),Toast.LENGTH_LONG).show()
                }
                savingDialog = null
                render()
            }
        }
    }
    private fun render() {
        root.removeAllViews()
        root.addView(label("Tarkastus Site", 26f).apply { setTypeface(null, Typeface.BOLD) })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for (i in 0..3) nav.addView(button(t(i)) { screen=i; render() }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(nav)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2),dp(8),dp(2),dp(8)) }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1,0,1f))
        if (screen != 3 && !ready) { body.addView(label(t(19))); return }
        when (screen) {
            0 -> { body.addView(label(t(0),22f)); body.addView(button(t(4)) { clientDialog(null) }); if(clients.isEmpty()) body.addView(label(t(15))); clients.forEach { c -> card(c.name, c.contact) { clientDialog(c) } } }
            1 -> { body.addView(label(t(1),22f)); body.addView(button(t(5)) { projectDialog(null) }); if(projects.isEmpty()) body.addView(label(t(15))); projects.forEach { p -> card(p.name, listOf(p.street,p.city,p.country,clients.find { it.id==p.clientId }?.name.orEmpty()).filter{it.isNotBlank()}.joinToString(" · ")) { projectDialog(p) } } }
            2 -> diaryScreen()
            3 -> settings()
        }
    }
    private fun card(title: String, subtitle: String, action: () -> Unit) {
        val box = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(12),dp(8),dp(12),dp(8)); background=background(Color.WHITE); isClickable=true; isFocusable=true; setOnClickListener { if(!busy) action() } }
        box.addView(label(title,18f).apply { setTypeface(null,Typeface.BOLD) })
        if(subtitle.isNotBlank()) box.addView(label(subtitle))
        body.addView(box, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin=dp(8) })
    }
    private fun field(container: LinearLayout, key: Int, value: String = "", multiline: Boolean = false): EditText {
        container.addView(label(t(key),14f))
        return EditText(this).apply { setText(value); setSingleLine(!multiline); if(multiline) minLines=3; container.addView(this) }
    }
    private fun spinner(container: LinearLayout, key: Int, names: List<String>, selected: Int): Spinner {
        container.addView(label(t(key),14f))
        return Spinner(this).apply { adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,names); setSelection(selected.coerceAtLeast(0)); container.addView(this) }
    }
    private fun dialog(title: Int, content: LinearLayout, save: () -> Boolean) {
        val scroll=ScrollView(this).apply { addView(content) }
        val dlg=AlertDialog.Builder(this).setTitle(t(title)).setView(scroll).setNegativeButton(t(14),null).setPositiveButton(t(13),null).create()
        dlg.setOnShowListener {
            dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (!busy && save()) {
                    if (busy) {
                        savingDialog = dlg
                        dlg.setCancelable(false)
                        dlg.setCanceledOnTouchOutside(false)
                        dlg.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = false
                        dlg.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled = false
                    } else dlg.dismiss()
                }
            }
        }
        dlg.show()
    }
    private fun form() = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(dp(18),dp(8),dp(18),dp(8)) }
    private fun invalid(): Boolean { Toast.makeText(this,t(17),Toast.LENGTH_SHORT).show(); return false }
    private fun clientDialog(old: Client?) {
        val f=form(); val name=field(f,7,old?.name.orEmpty()); val contact=field(f,8,old?.contact.orEmpty())
        dialog(4,f) { val n=name.text.toString().trim(); val c=contact.text.toString().trim()
            if(n.isBlank()) invalid() else { refresh { if(old==null) dao.insertClient(Client(name=n,contact=c)) else check(dao.updateClient(old.copy(name=n,contact=c,modifiedAt=Instant.now().toString()))==1) }; true }
        }
    }
    private fun projectDialog(old: Project?) {
        if(clients.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form(); val c=spinner(f,0,clients.map{it.name},clients.indexOfFirst{it.id==old?.clientId}); val name=field(f,7,old?.name.orEmpty()); val street=field(f,9,old?.street.orEmpty()); val city=field(f,10,old?.city.orEmpty()); val country=field(f,11,old?.country ?: "FI")
        dialog(5,f) { val n=name.text.toString().trim(); val a=street.text.toString().trim(); val ct=city.text.toString().trim(); val co=country.text.toString().trim().uppercase(java.util.Locale.ROOT); val client=clients[c.selectedItemPosition].id
            if(n.isBlank() || !co.matches(Regex("[A-Z]{2}"))) invalid() else { refresh { if(old==null) dao.insertProject(Project(clientId=client,name=n,street=a,city=ct,country=co)) else check(dao.updateProject(old.copy(clientId=client,name=n,street=a,city=ct,country=co,modifiedAt=Instant.now().toString()))==1) }; true }
        }
    }
    private fun diaryScreen() {
        body.addView(label(t(2),22f))
        body.addView(button(projects.find { it.id == diaryProjectId }?.name ?: t(31)) {
            val choices = listOf(t(31)) + projects.map { it.name + " · " + it.street }
            AlertDialog.Builder(this).setTitle(t(1)).setItems(choices.toTypedArray()) { _, i ->
                diaryProjectId = projects.getOrNull(i-1)?.id
                render()
            }.setNegativeButton(t(14),null).show()
        })
        body.addView(button(t(6)) { diaryDialog(null) })
        val shown = diary.filter { diaryProjectId == null || it.projectId == diaryProjectId }
        if (shown.isEmpty()) body.addView(label(t(15)))
        shown.forEach { d ->
            val summary = listOf(
                d.workPerformed, d.notes,
                d.workerCount?.let { t(25) + ": " + it }.orEmpty(),
                d.weather
            ).filter { it.isNotBlank() }.joinToString("\n")
            card(d.date + " · " + projects.find { it.id == d.projectId }?.name.orEmpty(), summary) { diaryDialog(d) }
        }
    }
    private fun diaryDialog(old: DiaryEntry?) {
        if(projects.isEmpty()) { Toast.makeText(this,t(16),Toast.LENGTH_LONG).show(); return }
        val f=form()
        val p=spinner(f,1,projects.map { it.name + " · " + it.street },projects.indexOfFirst { it.id == (old?.projectId ?: diaryProjectId) })
        val date=field(f,12,old?.date ?: LocalDate.now().toString()).apply { isFocusable = false; isClickable = true }
        date.setOnClickListener {
            val initial = runCatching { LocalDate.parse(date.text.toString()) }.getOrDefault(LocalDate.now())
            android.app.DatePickerDialog(this, { _, y,m,d -> date.setText(LocalDate.of(y,m+1,d).toString()) }, initial.year,initial.monthValue-1,initial.dayOfMonth).show()
        }
        val weather=field(f,24,old?.weather.orEmpty())
        val workers=field(f,25,old?.workerCount?.toString().orEmpty()).apply { inputType=android.text.InputType.TYPE_CLASS_NUMBER }
        val responsible=field(f,30,old?.responsible.orEmpty())
        val work=field(f,26,old?.workPerformed.orEmpty(),true)
        val deliveries=field(f,27,old?.deliveries.orEmpty(),true)
        val interruptions=field(f,28,old?.interruptions.orEmpty(),true)
        val safety=field(f,29,old?.safety.orEmpty(),true)
        val notes=field(f,20,old?.notes.orEmpty(),true)
        dialog(6,f) {
            val d=date.text.toString().trim()
            val n=notes.text.toString().trim()
            val w=work.text.toString().trim()
            val workerText=workers.text.toString().trim()
            val count=workerText.toIntOrNull()
            val project=projects[p.selectedItemPosition].id
            val we=weather.text.toString().trim()
            val re=responsible.text.toString().trim()
            val de=deliveries.text.toString().trim()
            val it=interruptions.text.toString().trim()
            val sa=safety.text.toString().trim()
            if (!DiaryValidation.valid(d,workerText,listOf(n,w,we,re,de,it,sa))) invalid()
            else {
                val entry=(old ?: DiaryEntry(projectId=project,date=d,notes=n)).copy(
                    projectId=project,date=d,notes=n,weather=we,workerCount=count,responsible=re,
                    workPerformed=w,deliveries=de,interruptions=it,safety=sa,modifiedAt=Instant.now().toString()
                )
                refresh { if(old==null) dao.insertDiary(entry) else check(dao.updateDiary(entry)==1) }
                true
            }
        }
    }
    private fun settings() {
        body.addView(label(t(3),22f))
        body.addView(label(t(21)))
        body.addView(button(Labels.names[language] ?: "English") { chooseLanguage("ui_language",21) })
        body.addView(label(t(22)))
        body.addView(button(Labels.names[prefs.getString("document_language","en")] ?: "English") { chooseLanguage("document_language",22) })
        body.addView(label("Tarkastus Workspace",20f))
        body.addView(label(t(23)))
    }
    private fun chooseLanguage(key: String, title: Int) {
        val codes=Labels.names.keys.toList()
        AlertDialog.Builder(this).setTitle(t(title)).setSingleChoiceItems(Labels.names.values.toTypedArray(),codes.indexOf(prefs.getString(key,"en"))) { d,index ->
            prefs.edit().putString(key,codes[index]).apply(); if(key=="ui_language") language=codes[index]; d.dismiss(); render()
        }.setNegativeButton(t(14),null).show()
    }
}
