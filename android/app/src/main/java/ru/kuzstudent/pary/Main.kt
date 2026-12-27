package ru.kuzstudent.pary

import android.app.*
import android.appwidget.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.*
import android.widget.*
import org.json.JSONObject
import java.time.*
import java.time.temporal.ChronoUnit

class Main:Activity(){
 private var id=0
 private var configuring=false
 private var editing=false
 private var syncing=false
 private var lastDay=LocalDate.now()
 private var lastMinute=nowTime()
 private val tick=object:Runnable{
  override fun run(){
   if(lastDay!=today&&day==lastDay)day=today
   if(!editing&&(lastDay!=today||lastMinute!=nowTime())){
    data=table(opt.group)
    draw()
   }
   lastDay=today;lastMinute=nowTime()
   window.decorView.postDelayed(this,60000L-System.currentTimeMillis()%60000L)
  }
 }
 override fun onResume(){
  super.onResume()
  tick.run()
  if(!syncing&&!fresh(opt.group)&&!prefs().getBoolean("error"+opt.group,false))refresh(false)
 }
 override fun onPause(){
  window.decorView.removeCallbacks(tick)
  super.onPause()
 }
 private var day=LocalDate.now()
 private lateinit var opt:Choice
 private lateinit var p:Palette
 private var data:Table?=null
 private val today get()=LocalDate.now()
 private val density get()=resources.displayMetrics.density
 private fun dp(n:Int)=(n*density+.5f).toInt()
 private val fill=-1
 private val wrap=-2
 private fun shape(color:Int,r:Int=18,stroke:Int?=null)=GradientDrawable().apply{
  setColor(color);cornerRadius=dp(r).toFloat();if(stroke!=null)setStroke(dp(1),stroke)
 }
 private fun tint(c:Int,percent:Int)=Color.argb(percent*255/100,Color.red(c),Color.green(c),Color.blue(c))
 private fun ink(c:Int)=if(Color.luminance(c)>.23)Color.rgb(24,22,40) else Color.WHITE
 private fun LinearLayout.put(v:View,h:Int=wrap,wt:Float=0f,gap:Int=0,width:Int=fill){
  val horizontal=orientation==LinearLayout.HORIZONTAL
  addView(v,LinearLayout.LayoutParams(if(wt>0f)0 else if(horizontal&&width==fill)wrap else width,if(h<0)h else dp(h),wt).apply{
   if(horizontal)marginStart=dp(gap) else topMargin=dp(gap)
  })
 }
 private fun LinearLayout.box(row:Boolean=false,gap:Int=0,wt:Float=0f,pad:Int=0,bg:Int?=null):LinearLayout{
  val b=LinearLayout(this@Main).apply{
   orientation=if(row)LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
   gravity=if(row)Gravity.CENTER_VERTICAL else Gravity.START
   if(bg!=null)background=shape(bg,21)
   setPadding(dp(pad),dp(pad),dp(pad),dp(pad))
  };put(b,wt=wt,gap=gap);return b
 }
 private fun LinearLayout.label(s:String,size:Int=15,c:Int=p.fg,bold:Boolean=false,gap:Int=0,wt:Float=0f,h:Int=wrap,center:Boolean=false):TextView{
  val v=TextView(this@Main).apply{
   text=s;textSize=size.toFloat();setTextColor(c)
   gravity=if(center)Gravity.CENTER else Gravity.CENTER_VERTICAL
   if(bold)typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
   setLineSpacing(0f,1.08f)
  };put(v,h,wt,gap);return v
 }
 private fun LinearLayout.btn(s:String,active:Boolean=false,wt:Float=0f,gap:Int=0,size:Int=14,fn:()->Unit):TextView{
  val b=label(s,size,if(active)ink(p.ac) else p.fg,true,gap,wt,46,true)
  b.setPadding(dp(9),0,dp(9),0)
  b.background=shape(if(active)p.ac else p.card,16)
  b.setOnClickListener{fn()};return b
 }
 private fun notify(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
 override fun onCreate(state:Bundle?){
  super.onCreate(state)
  configuring=intent.action==AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
  if(configuring)setResult(RESULT_CANCELED)
  val requested=if(configuring)intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1) else intent.getIntExtra("widget",0)
  if(requested!=0&&AppWidgetManager.getInstance(this).getAppWidgetInfo(requested)?.provider!=ComponentName(this,ScheduleWidget::class.java)){finish();return}
  id=requested
  editing=state?.getBoolean("editing")?: (configuring||intent.getBooleanExtra("edit",false))
  opt=choice(id)
  if(state!=null)opt=Choice(state.getString("group")!!,state.getInt("sub"),state.getString("theme")!!,state.getInt("alpha"),state.getBoolean("light"))
  day=runCatching{LocalDate.parse(state?.getString("day")?:intent.getStringExtra("day"))}.getOrDefault(today)
  if(day.year !in 2000..2099)day=today
  data=table(opt.group)
  draw()
  if(!fresh(opt.group))refresh(false)
 }
 override fun onSaveInstanceState(out:Bundle){
  super.onSaveInstanceState(out)
  out.putBoolean("editing",editing);out.putString("group",opt.group);out.putInt("sub",opt.sub)
  out.putString("theme",opt.theme);out.putInt("alpha",opt.alpha);out.putBoolean("light",opt.light);out.putString("day",day.toString())
 }
 private fun applyChoice(next:Choice){
  val change=opt.group!=next.group
  opt=next
  if(change)data=table(opt.group)
  if(!configuring){opt.save(this,id);if(id>0)updateCard(id)}
  draw()
  if(change&&!fresh(opt.group))refresh(false)
 }
 private fun refresh(manual:Boolean){
  if(syncing&&manual)return
  val name=opt.group
  syncing=true
  io.execute{
   val ok=applicationContext.syncGroup(name)
   applicationContext.refreshWidgets()
   runOnUiThread{
    if(!isDestroyed&&!isFinishing&&opt.group==name){
     syncing=false;data=table(name);if(!editing||manual)draw()
     if(manual)notify(if(ok)"Расписание обновлено" else "Нет соединения. Сохранена прежняя копия")
    }
   }
   applicationContext.syncCatalog()
  }
 }
 private fun go(d:LocalDate){day=d;draw()}
 private fun draw(){
  p=palette(opt)
  window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.bg))
  window.decorView.systemUiVisibility=if(Color.luminance(p.bg)>.45)View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
  val scroll=ScrollView(this).apply{isFillViewport=true;setBackgroundColor(p.bg)}
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  scroll.addView(root,FrameLayout.LayoutParams(fill,wrap))
  val side=maxOf(dp(18),(resources.displayMetrics.widthPixels-dp(620))/2)
  root.setPadding(side,dp(20),side,dp(32))
  if(android.os.Build.VERSION.SDK_INT>=35)scroll.setOnApplyWindowInsetsListener{_,insets->
   val bars=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
   root.setPadding(side+bars.left,bars.top+dp(14),side+bars.right,bars.bottom+dp(24));insets
  }
  if(editing)settings(root) else agenda(root)
  setContentView(scroll)
 }
 private fun header(root:LinearLayout){
  val top=root.box(row=true)
  val name=top.box(wt=1f)
  name.label(opt.group+"  ⌄",25,p.fg,true)
  name.label("КузГТУ  ·  "+day.fmt("d MMMM yyyy"),13,p.muted,gap=2)
  name.setOnClickListener{groupsDialog()}
  top.btn("↻",size=23){if(!syncing){notify("Проверяем расписание…");refresh(true)}}.contentDescription="Обновить"
  top.btn("⚙",gap=8,size=22){editing=true;draw()}.contentDescription="Внешний вид и виджет"
 }
 private fun subgroups(root:LinearLayout){
  val subs=data?.subs.orEmpty()
  if(subs.isEmpty())return
  val row=root.box(row=true,gap=17)
  row.label("Подгруппа",13,p.muted,wt=1f)
  for(i in listOf(0)+subs)row.btn(if(i==0)"Все" else "$i-я",opt.sub==i,gap=6){applyChoice(opt.copy(sub=i))}
 }
 private fun picker(){
  DatePickerDialog(this,{_,y,m,d->go(LocalDate.of(y,m+1,d))},day.year,day.monthValue-1,day.dayOfMonth).show()
 }
 private fun agenda(root:LinearLayout){
  header(root);subgroups(root)
  val head=root.box(row=true,gap=19)
  head.btn("‹",size=22){go(day.minusWeeks(1))}.contentDescription="Предыдущая неделя"
  head.label(day.fmt("LLLL yyyy").replaceFirstChar{it.uppercase()}+"  ⌄",17,p.fg,true,wt=1f,h=46,center=true).setOnClickListener{picker()}
  head.btn("›",size=22){go(day.plusWeeks(1))}.contentDescription="Следующая неделя"
  val rail=root.box(row=true,gap=10)
  for(i in 0..6){
   val date=day.monday().plusDays(i.toLong())
   val chosen=date==day
   val color=if(chosen)ink(p.ac) else if(date==today)p.ac else p.fg
   val cell=rail.box(gap=if(i==0)0 else 3,wt=1f)
   cell.background=shape(if(chosen)p.ac else Color.TRANSPARENT,16)
   cell.label(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[i],12,if(chosen)color else p.muted,h=24,center=true)
   cell.label(date.dayOfMonth.toString(),17,color,true,h=23,center=true)
   cell.label(if(data?.rows(date,opt.sub)?.isNotEmpty()==true)"•" else "",14,if(chosen)color else p.ac,h=16,center=true)
   cell.setOnClickListener{go(date)}
  }
  val rows=data?.rows(day,opt.sub).orEmpty()
  val known=data?.days?.containsKey(day)==true
  val clock=nowTime()
  val next=rows.firstOrNull{day==today&&it.end>clock}
  val hero=root.box(gap=16,pad=20,bg=p.ac)
  val on=ink(p.ac)
  hero.label(if(day==today)"СЕГОДНЯ   /   "+day.fmt("d MMMM") else day.fmt("EEEE, d MMMM").uppercase(ru),12,on,true)
  val label=when{
   !known->"Нет данных"
   rows.isEmpty()->"Пар нет"
   next!=null->(if(next.start<=clock)"Сейчас" else "Дальше")+"  ·  "+next.start
   day==today->"Пары закончились"
   else->when(val count=rows.distinctBy{it.slot}.size){1->"1 пара";in 2..4->"$count пары";else->"$count пар"}
  }
  hero.label(label,25,on,true,6)
  if(next!=null)hero.label(rows.filter{it.slot==next.slot}.joinToString("\n"){it.short+"  ·  "+it.room},14,on,gap=6)
  else if(rows.isEmpty()){
   val later=data?.upcoming(day,opt.sub)
   val last=data?.days?.keys?.lastOrNull{it<day&&data!!.rows(it,opt.sub).isNotEmpty()}
   val target=later?:last
   if(target!=null){
    hero.label((if(later!=null)"Следующая пара" else "Последняя пара в расписании")+"  ·  "+target.fmt("d MMM")+"   →",14,on,true,8)
    hero.setOnClickListener{go(target)}
   }else hero.label("Попробуйте обновить расписание",14,on,gap=5)
  }
  for(l in rows){
   val current=day==today&&l.start<=clock&&clock<l.end
   val card=root.box(gap=12,pad=16,bg=p.card)
   if(current)card.background=shape(p.card,21,p.ac)
   val info=card.box(row=true)
   info.label(l.start+" – "+l.end,16,p.ac,true,wt=1f)
   info.label(if(l.sub==0)"Вся группа" else l.sub.toString()+"-я подгруппа",12,p.muted)
   card.label(l.name,17,p.fg,true,10)
   if(l.teacher.isNotEmpty()||l.room.isNotEmpty())card.label(listOf(l.teacher,l.room).filter{it.isNotBlank()}.joinToString("   ·   "),14,p.muted,gap=7)
   if(l.kind.isNotEmpty())card.label(l.kind+(if(current)"   ·   Сейчас" else ""),13,p.ac,true,8)
  }
  if(day!=today)root.btn("Сегодня",gap=14){go(today)}
  val actions=root.box(row=true,gap=14)
  actions.btn("Весь год  ↗",wt=1f){openSite()}
  actions.btn("Виджет",wt=1f,gap=9){editing=true;draw()}
  root.label(state(opt.group),12,p.muted,gap=16,center=true)
 }
 private fun openSite(){
  val url=Uri.parse(SITE).buildUpon().appendQueryParameter("group",opt.group).appendQueryParameter("week",day.monday().toString()).appendQueryParameter("preview","1").appendQueryParameter("sub",opt.sub.toString()).build()
  runCatching{startActivity(Intent(Intent.ACTION_VIEW,url))}.onFailure{notify("Браузер недоступен")}
 }
 private fun groupsDialog(){
  val list=groups()
  val content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(10),dp(16),0)}
  val search=EditText(this).apply{hint="Например, ииб251";setSingleLine()}
  content.put(search,54)
  val items=ListView(this);content.put(items,360)
  val dialog=AlertDialog.Builder(this).setTitle("Учебная группа").setView(content).setNegativeButton("Закрыть",null).create()
  fun matches(s:String){
   val query=s.lowercase().replace("-","").replace(" ","")
   val results=list.filter{it.name.lowercase().replace("-","").contains(query)}
   items.adapter=ArrayAdapter(this,android.R.layout.simple_list_item_1,results.map{it.name+"     ·     "+it.subtitle})
   items.setOnItemClickListener{_,_,i,_->dialog.dismiss();applyChoice(opt.copy(group=results[i].name,sub=0))}
  }
  matches("")
  search.addTextChangedListener(object:android.text.TextWatcher{
   override fun afterTextChanged(s:android.text.Editable?){matches(s.toString())}
   override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
   override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
  })
  dialog.show()
 }
 private fun settings(root:LinearLayout){
  val head=root.box(row=true)
  if(!configuring)head.btn("‹",size=22){editing=false;draw()}
  head.label(if(configuring||id>0)"Настройка виджета" else "Внешний вид",22,p.fg,true,10,1f)
  root.label("Пары  /  КузГТУ",13,p.muted,gap=5)
  root.btn("Группа     "+opt.group+"   ⌄",gap=16){groupsDialog()}
  subgroups(root)
  val sample=root.box(gap=18,pad=17,bg=tint(p.card,opt.alpha))
  val dayWithData=data?.days?.keys?.firstOrNull{it>=day&&data!!.rows(it,opt.sub).isNotEmpty()}?:data?.days?.keys?.lastOrNull{data!!.rows(it,opt.sub).isNotEmpty()}
  sample.label(opt.title+"   ·   "+(dayWithData?.fmt("d MMM")?:"Пары"),14,p.ac,true)
  dayWithData?.let{data?.rows(it,opt.sub)?.take(2)?.forEach{l->
   sample.label(l.start+"    "+l.short,15,p.fg,true,9);sample.label(l.details,12,p.muted,gap=3)
  }}
  if(configuring)root.btn("Сохранить виджет",true,gap=14){complete()}
  if(id==0)root.btn("Добавить на главный экран",true,gap=14){pin()}
  root.label("Потяни за края виджета на главном экране, чтобы изменить размер. В большом формате появится календарь.",13,p.muted,gap=10)
  val mode=root.box(row=true,gap=15)
  mode.btn("Тёмная",!opt.light,1f){applyChoice(opt.copy(light=false))}
  mode.btn("Светлая",opt.light,1f,8){applyChoice(opt.copy(light=true))}
  root.btn("Тема   ·   "+opt.theme+"   ⌄",gap=10){
   val themes=palettes(opt.light)
   val names=themes.keys.toTypedArray()
   val adapter=object:ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,names){
    override fun getView(position:Int,convertView:View?,parent:ViewGroup):View{
     val row=super.getView(position,convertView,parent) as TextView
     val t=themes.getValue(names[position])
     row.setBackgroundColor(t.bg);row.setTextColor(t.ac);row.text="●    "+names[position]+if(names[position]==opt.theme)"    ✓" else ""
     return row
    }
   }
   AlertDialog.Builder(this).setTitle("Палитра").setAdapter(adapter){_,i->applyChoice(opt.copy(theme=names[i]))}.show()
  }
  val opacity=root.label("Непрозрачность виджета   "+opt.alpha+"%",14,p.muted,gap=16)
  val seek=SeekBar(this).apply{max=70;progress=opt.alpha-30}
  seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
   override fun onProgressChanged(v:SeekBar,value:Int,fromUser:Boolean){opacity.text="Непрозрачность виджета   "+(value+30)+"%";sample.background=shape(tint(p.card,value+30),21)}
   override fun onStartTrackingTouch(v:SeekBar){}
   override fun onStopTrackingTouch(v:SeekBar){applyChoice(opt.copy(alpha=v.progress+30))}
  })
  root.put(seek,44)
  root.btn("Импорт темы из JSON",gap=6){
   val request=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)}
   startActivityForResult(request,10)
  }
  root.label("Для переноса цветов скачай тему в настройках сайта или виджета Windows.",13,p.muted,gap=9)
  if(!configuring)root.btn("Готово",gap=14){if(id>0)finish() else {editing=false;draw()}}
 }
 private fun complete(){
  opt.save(this,id)
  updateCard(id);schedule()
  setResult(RESULT_OK,Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish()
 }
 private fun pin(){
  val manager=AppWidgetManager.getInstance(this)
  val hint="Зажми свободное место на главном экране → Виджеты → Пары"
  if(!manager.isRequestPinAppWidgetSupported){notify(hint);return}
  opt.save(this,0)
  val result=manager.requestPinAppWidget(ComponentName(this,ScheduleWidget::class.java),null,null)
  if(!result)notify(hint)
 }
 override fun onActivityResult(requestCode:Int,resultCode:Int,result:Intent?){
  super.onActivityResult(requestCode,resultCode,result)
  val uri=result?.data?:return
  if(requestCode!=10||resultCode!=RESULT_OK)return
  runCatching{
   val stream=contentResolver.openInputStream(uri)?:error("file")
   val bytes=ByteArray(65537)
   var used=0
   stream.use{while(used<bytes.size){val n=it.read(bytes,used,bytes.size-used);if(n<0)break;used+=n}}
   require(used<bytes.size)
   val obj=JSONObject(String(bytes,0,used,Charsets.UTF_8))
   imported(obj)
   val base=obj.optString("name","Своя тема").take(32).trim().ifEmpty{"Своя тема"}
   var name=base;var num=1;val themes=palettes(false)
   while(themes.containsKey(name)){name=base+" · "+(++num)}
   prefs().edit().putString("custom:"+name,obj.toString()).apply()
   applyChoice(opt.copy(theme=name,alpha=obj.optJSONObject("config")?.optInt("wOpacity",100)?.coerceIn(30,100)?:100))
  }.onFailure{notify("Выберите файл темы из настроек расписания")}
 }
 override fun onBackPressed(){if(editing&&!configuring){editing=false;draw()}else super.onBackPressed()}
}
