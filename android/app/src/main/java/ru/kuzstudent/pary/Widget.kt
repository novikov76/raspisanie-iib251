package ru.kuzstudent.pary

import android.app.*
import android.app.job.*
import android.appwidget.*
import android.content.*
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import android.text.*
import android.text.style.*
import android.graphics.*
import android.util.TypedValue
import android.util.SizeF
import android.os.Build
import java.time.*
import java.util.concurrent.Executors

// One inexact alarm per app, never a polling process or exact alarm permission.
private fun Context.transition(cancel:Boolean=false){
 val system=getSystemService(AlarmManager::class.java)
 val intent=Intent(this,ScheduleWidget::class.java).setAction(packageName+".transition")
 val callback=PendingIntent.getBroadcast(this,91,intent,FLAGS)
 if(cancel){system.cancel(callback);return}
 val now=ZonedDateTime.now()
 val midnight=now.toLocalDate().plusDays(1).atStartOfDay(now.zone)
 val next=ends.map{now.toLocalDate().atTime(LocalTime.parse(it)).atZone(now.zone)}.firstOrNull{it>now}?:midnight
 system.set(AlarmManager.RTC,next.toInstant().toEpochMilli(),callback)
}
val io=Executors.newSingleThreadExecutor()
fun Context.widgets()=AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this,ScheduleWidget::class.java))
fun Context.selected(id:Int):LocalDate{
 val s=prefs().getString("date$id","")!!
 return if(s.substringBefore('/')==LocalDate.now().toString())LocalDate.parse(s.substringAfter('/')) else LocalDate.now()
}
fun Context.refreshWidgets(){
 for(id in widgets())updateCard(id)
}
fun Context.updateCard(id:Int){
 val manager=AppWidgetManager.getInstance(this)
 val options=manager.getAppWidgetOptions(id)
 val wide=resources.configuration.orientation==2
 val width=options.getInt(if(wide)"appWidgetMaxWidth" else "appWidgetMinWidth",260)
 val height=options.getInt(if(wide)"appWidgetMinHeight" else "appWidgetMaxHeight",130)
 val opt=choice(id)
 val data=table(opt.group)
 val day=selected(id)
 // One UI may supply distinct sizes for landscape and portrait. Let the host choose.
 if(Build.VERSION.SDK_INT>=31){
  val sizes=options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty().distinct().filter{it.width>0&&it.height>0}
  if(sizes.size in 1..4){
   manager.updateAppWidget(id,RemoteViews(sizes.associateWith{card(id,opt,data,day,it.width.toInt(),it.height.toInt())}))
   return
  }
 }
 manager.updateAppWidget(id,card(id,opt,data,day,width,height))
}
private const val FLAGS=PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
fun Context.card(id:Int,opt:Choice,data:Table?,date:LocalDate,w:Int,h:Int):RemoteViews{
 val p=palette(opt)
 val today=LocalDate.now()
 val now=nowTime()
 val small=w<208
 val calendar=h>=290&&!small
 val rowSpace=h-58-(if(calendar)196 else 0)
 val n=if(small)1 else (rowSpace/36).coerceIn(1,if(calendar||h>=186)3 else 2)
 val v=RemoteViews(packageName,R.layout.widget)
 fun visible(view:Int,on:Boolean)=v.setViewVisibility(view,if(on)View.VISIBLE else View.GONE)
 fun text(view:Int,s:CharSequence,c:Int=p.fg){v.setTextViewText(view,s);v.setTextColor(view,c)}
 fun act(view:Int,action:String,day:LocalDate=date){
  val intent=Intent(this,ScheduleWidget::class.java).setAction(packageName+"."+action).setData(Uri.parse("pary://widget/$id/$day/$action"))
  v.setOnClickPendingIntent(view,PendingIntent.getBroadcast(this,0,intent,FLAGS))
 }
 fun open(view:Int,edit:Boolean=false){
  val i=Intent(this,Main::class.java).setData(Uri.parse("pary://open/$id/$date/$edit")).putExtra("widget",id).putExtra("day",date.toString()).putExtra("edit",edit)
  v.setOnClickPendingIntent(view,PendingIntent.getActivity(this,0,i,FLAGS))
 }
 v.setInt(R.id.background,"setColorFilter",p.bg)
 v.setInt(R.id.background,"setImageAlpha",opt.alpha*255/100)
 text(R.id.title,(if(w<304)opt.group else opt.title)+" ⌄",p.ac);open(R.id.title,true)
 // Respect the font scale while reserving enough room for both lines in a small cell.
 fun size(view:Int,sp:Float){
  val factor=resources.configuration.fontScale.coerceIn(0.9f,1.18f)
  v.setTextViewTextSize(view,TypedValue.COMPLEX_UNIT_DIP,sp*factor)
 }
 size(R.id.title,if(w<260)12f else 14f)
 size(R.id.day,11f)
 visible(R.id.prev,!small);visible(R.id.next,!small);visible(R.id.day,!small)
 text(R.id.day,if(date==today)"Сегодня" else date.fmt("d MMM"),p.fg)
 for(item in listOf(R.id.prev,R.id.next,R.id.refresh,R.id.left,R.id.right))v.setTextColor(item,p.ac)
 act(R.id.prev,"day",date.minusDays(1));act(R.id.next,"day",date.plusDays(1));act(R.id.day,"day",today);act(R.id.refresh,"refresh")
 val all=data?.rows(date,opt.sub).orEmpty()
 val remaining=if(date==today)all.filter{it.end>now} else all
 val upcoming=data?.upcoming(date,opt.sub)
 val ids=intArrayOf(R.id.r0,R.id.r1,R.id.r2)
 val shown=maxOf(1,minOf(n,remaining.size))
 for((i,view) in ids.withIndex()){
  visible(intArrayOf(R.id.line0,R.id.line1,R.id.line2)[i],i<shown);if(i>=shown)continue
  val l=remaining.getOrNull(i)
  val title=when{
   l!=null->if(small)l.start+"  "+l.short else l.short
   data==null||date !in data.days->"Нет данных"
   all.isEmpty()->"Пар нет"
   else->"Пары закончились"
  }
  val note=when{
   l!=null -> if(small)listOf(l.room,if(l.sub!=0)l.sub.toString()+" п/г" else "").filter{it.isNotBlank()}.joinToString(" · ") else l.details
   upcoming!=null->"Дальше · "+upcoming.fmt("d MMM")+" в "+data!!.rows(upcoming,opt.sub).first().start
   data==null||date !in data.days->"Нажмите ↻"
   else->"Открыть расписание"
  }
  val font=if(small)12f else if(rowSpace/shown>=43)15f else 13f
  val chars=((w-(if(small)24 else 90))/(font*.56f*resources.configuration.fontScale.coerceIn(.9f,1.18f))).toInt().coerceAtLeast(9)
  val line=if(title.length>chars)title.take(chars-1)+"…" else title
  val clockId=intArrayOf(R.id.t0,R.id.t1,R.id.t2)[i]
  visible(clockId,l!=null&&!small)
  if(l!=null&&!small){
   val kind=when(l.kind){"Лабораторная"->"Лаб.";"Практика"->"Пр.";"Лекция"->"Лек.";"Экзамен"->"Экз.";"Консультация"->"Конс.";else->l.kind.take(6)}
   val clock=SpannableString(l.start+"\n"+kind)
   clock.setSpan(StyleSpan(Typeface.BOLD),0,5,33)
   if(kind.isNotEmpty())clock.setSpan(RelativeSizeSpan(.78f),6,clock.length,33)
   text(clockId,clock,p.ac);size(clockId,font);open(clockId)
  }
  size(view,font)
  v.setInt(view,"setGravity",if(l==null)android.view.Gravity.CENTER else android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL)
  val styled=SpannableString(line+"\n"+note)
  styled.setSpan(StyleSpan(Typeface.BOLD),0,line.length,33)
  if(l!=null&&small)styled.setSpan(ForegroundColorSpan(p.ac),0,5,33)
  if(note.isNotEmpty()){
   styled.setSpan(ForegroundColorSpan(p.muted),line.length+1,styled.length,33)
   styled.setSpan(RelativeSizeSpan(.86f),line.length+1,styled.length,33)
  }
  text(view,styled);open(view)
 }
 text(R.id.status,if(small)date.fmt("EEE, d MMM")+(if(opt.sub>0)"  ·  "+opt.sub+" п/г" else "") else (if(w<304&&opt.sub>0)opt.sub.toString()+" п/г · " else "")+(if(remaining.size>n)"Ещё "+(remaining.size-n)+" · " else "")+state(opt.group),p.muted)
 open(R.id.status)
 visible(R.id.grid,calendar);visible(R.id.month,calendar)
 if(calendar){
  text(R.id.monthTitle,date.fmt("LLLL yyyy").replaceFirstChar{it.uppercase()},p.fg)
  act(R.id.monthTitle,"day",today);act(R.id.left,"day",date.minusMonths(1));act(R.id.right,"day",date.plusMonths(1))
  val start=date.withDayOfMonth(1).monday()
  for(i in 0..48){
   val cell=resources.getIdentifier("d$i","id",packageName)
   if(i<7){text(cell,listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[i],p.muted);continue}
   val d=start.plusDays(i-7L)
   val busy=data?.rows(d,opt.sub)?.isNotEmpty()==true
   val s=SpannableString(d.dayOfMonth.toString()+(if(busy&&d!=date)"•" else ""))
   if(busy&&d!=date)s.setSpan(ForegroundColorSpan(if(d==date)p.bg else p.dots),s.length-1,s.length,33)
   text(cell,s,when{d==date->p.bg;d==today->p.today;d.month!=date.month->p.muted;else->p.fg})
   val mark=resources.getIdentifier("mark$i","id",packageName)
   visible(mark,d==date)
   if(d==date)v.setInt(mark,"setColorFilter",p.ac)
   act(cell,"day",d)
  }
 }
 return v
}

private const val PERIODIC=351
private const val ONCE=352
fun Context.schedule(force:Boolean=false){
 val jobs=getSystemService(JobScheduler::class.java)
 if(widgets().isEmpty()){jobs.cancel(PERIODIC);jobs.cancel(ONCE);transition(true);return}
 transition()
 val service=ComponentName(this,Sync::class.java)
 if(jobs.getPendingJob(PERIODIC)==null)jobs.schedule(JobInfo.Builder(PERIODIC,service).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).setPeriodic(10800000L).build())
 if(force)jobs.schedule(JobInfo.Builder(ONCE,service).setOverrideDeadline(1000).build())
}
class Sync:JobService(){
 @Volatile private var canceled=false
 override fun onStartJob(params:JobParameters):Boolean{
  canceled=false
  io.execute{
   try{
    for(name in widgets().map{choice(it).group}.distinct()){
     if(canceled)break
     if(params.jobId==ONCE||!fresh(name))syncGroup(name)
    }
    refreshWidgets()
    if(!canceled)syncCatalog()
   }finally{if(!canceled)jobFinished(params,false)}
  }
  return true
 }
 override fun onStopJob(params:JobParameters):Boolean{canceled=true;return true}
}
class ScheduleWidget:AppWidgetProvider(){
 override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){ids.forEach{
  if(!c.prefs().contains("opt$it"))c.choice(0).save(c,it)
  c.updateCard(it)
 };c.schedule()}
 override fun onAppWidgetOptionsChanged(c:Context,m:AppWidgetManager,id:Int,b:Bundle){c.updateCard(id)}
 override fun onDeleted(c:Context,ids:IntArray){for(id in ids)c.prefs().edit().remove("opt$id").remove("date$id").apply()}
 override fun onDisabled(c:Context){
  c.transition(true)
  val jobs=c.getSystemService(JobScheduler::class.java)
  jobs.cancel(PERIODIC);jobs.cancel(ONCE)
 }
 override fun onReceive(c:Context,i:Intent){
  when(i.action){
   c.packageName+".day",c.packageName+".refresh"->{
    val parts=i.data?.pathSegments?:return
    val id=parts.firstOrNull()?.toIntOrNull()?:return
    if(id !in c.widgets())return
    if(i.action!!.endsWith(".refresh")){
     val status=RemoteViews(c.packageName,R.layout.widget)
     status.setTextViewText(R.id.status,"Обновление…")
     AppWidgetManager.getInstance(c).partiallyUpdateAppWidget(id,status)
     c.schedule(true)
    }
    else{
     c.prefs().edit().putString("date$id",LocalDate.now().toString()+"/"+parts[1]).apply()
     c.updateCard(id)
    }
   }
   c.packageName+".transition",Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_DATE_CHANGED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_MY_PACKAGE_REPLACED->{c.refreshWidgets();c.schedule()}
   else->super.onReceive(c,i)
  }
 }
}
