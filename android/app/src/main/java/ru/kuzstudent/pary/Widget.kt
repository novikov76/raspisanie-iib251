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
 val small=w<244
 val calendar=h>=290&&!small
 val rowSpace=h-63-(if(calendar)186 else 0)
 val rowMin=36f*resources.configuration.fontScale.coerceIn(1f,1.12f)
 val n=if(small)1 else (rowSpace/rowMin).toInt().coerceIn(1,3)
 val v=RemoteViews(packageName,R.layout.widget)
 fun visible(view:Int,on:Boolean)=v.setViewVisibility(view,if(on)View.VISIBLE else View.GONE)
 fun text(view:Int,s:CharSequence,c:Int=p.fg){v.setTextViewText(view,s);v.setTextColor(view,c)}
 fun act(view:Int,action:String,day:LocalDate=date){
  if(id==0)return
  val intent=Intent(this,ScheduleWidget::class.java).setAction(packageName+"."+action).setData(Uri.parse("pary://widget/$id/$day/$action"))
  v.setOnClickPendingIntent(view,PendingIntent.getBroadcast(this,0,intent,FLAGS))
 }
 fun open(view:Int,edit:Boolean=false){
  if(id==0)return
  val i=Intent(this,Main::class.java).setData(Uri.parse("pary://open/$id/$date/$edit")).putExtra("widget",id).putExtra("day",date.toString()).putExtra("edit",edit)
  v.setOnClickPendingIntent(view,PendingIntent.getActivity(this,0,i,FLAGS))
 }
 fun paint(view:Int,c:Int,opacity:Int=100){
  v.setInt(view,"setColorFilter",c)
  v.setInt(view,"setImageAlpha",opacity*255/100)
 }
 val ink=if(Color.luminance(p.ac)>.23)Color.rgb(24,22,40) else Color.WHITE
 paint(R.id.background,p.bg,opt.alpha)
 visible(R.id.logo,w>=268)
 paint(R.id.logoTile,p.ac);paint(R.id.logoInk,ink);open(R.id.logo,true)
 text(R.id.title,(if(w<350)opt.group else opt.title)+" ⌄",p.fg);open(R.id.title,true)
 val factor=resources.configuration.fontScale.coerceIn(.9f,1.12f)
 fun size(view:Int,sp:Float){v.setTextViewTextSize(view,TypedValue.COMPLEX_UNIT_DIP,sp*factor)}
 size(R.id.title,if(w<260)12f else 14f)
 size(R.id.day,11f)
 visible(R.id.nav,!small)
 paint(R.id.navTile,p.card,opt.alpha)
 paint(R.id.refresh,p.ac)
 text(R.id.day,if(date==today)"Сегодня" else date.fmt("d MMM"),p.fg)
 for(item in listOf(R.id.prev,R.id.next,R.id.left,R.id.right))v.setTextColor(item,p.ac)
 act(R.id.prev,"day",date.minusDays(1));act(R.id.next,"day",date.plusDays(1));act(R.id.day,"day",today);act(R.id.refresh,"refresh")
 val all=data?.rows(date,opt.sub).orEmpty()
 val remaining=if(date==today)all.filter{it.end>now} else all
 val pages=maxOf(1,(remaining.size+n-1)/n)
 val page=if(prefs().getString("pageDate$id","")==date.toString())prefs().getInt("page$id",0).mod(pages) else 0
 val first=minOf(page*n,(remaining.size-n).coerceAtLeast(0))
 val shown=remaining.drop(first).take(n)
 val rowHeight=rowSpace/maxOf(1,shown.size)
 visible(R.id.empty,shown.isEmpty())
 if(shown.isEmpty()){
  val later=data?.upcoming(date,opt.sub)
  val last=data?.days?.keys?.lastOrNull{it<date&&data.rows(it,opt.sub).isNotEmpty()}
  val target=later?:last
  val title=when{data==null||date !in data.days->"Нет данных";all.isEmpty()->"Пар нет";else->"Пары закончились"}
  val note=when{
   target==null->"Открыть расписание  ›"
   small->target.fmt("d MMM")+"  →"
   later!=null->"Следующая пара  ·  "+later.fmt("d MMM")+" в "+data!!.rows(later,opt.sub).first().start+"  ›"
   else->"Последняя пара  ·  "+target.fmt("d MMM")+"   →"
  }
  paint(R.id.emptyTile,p.ac,opt.alpha.coerceAtLeast(65))
  text(R.id.emptyDate,date.fmt("EEE, d MMMM").uppercase(ru),ink)
  visible(R.id.emptyDate,rowSpace>=78&&!small)
  size(R.id.emptyDate,10f)
  text(R.id.emptyTitle,title,ink);size(R.id.emptyTitle,if(small||rowSpace<64)14f else if(rowSpace>=90)23f else 18f)
  text(R.id.emptyInfo,note,ink);size(R.id.emptyInfo,if(small)10f else 12f)
  visible(R.id.emptyInfo,rowSpace>=49)
  if(target!=null&&!small)act(R.id.empty,"day",target) else open(R.id.empty)
 }
 val ids=intArrayOf(R.id.r0,R.id.r1,R.id.r2)
 for((i,view) in ids.withIndex()){
  val row=intArrayOf(R.id.line0,R.id.line1,R.id.line2)[i]
  visible(row,i<shown.size)
  if(i>=shown.size)continue
  open(row)
  val l=shown[i]
  val tone=when(l.sub){
   2->if(Color.luminance(p.card)<.25)color("80dfce") else color("006863")
   3->if(Color.luminance(p.card)<.25)color("f2bb86") else color("994010")
   else->p.ac
  }
  val current=date==today&&now>=l.start&&now<l.end
  val compact=rowHeight<43||w<260
  val font=if(small)12f else if(compact)13f else 14f
  val showRoom=w>=253&&l.room.length in 1..6
  val kind=when(l.kind){"Лабораторная"->"Лаб.";"Практика"->"Пр.";"Лекция"->"Лек.";"Экзамен"->"Экз.";"Консультация"->"Конс.";else->l.kind.take(6)}
  val tile=intArrayOf(R.id.tile0,R.id.tile1,R.id.tile2)[i]
  paint(tile,if(current)tone else p.card,if(current)18 else opt.alpha)
  val rail=intArrayOf(R.id.rail0,R.id.rail1,R.id.rail2)[i]
  visible(rail,!small);paint(rail,tone)
  val clockId=intArrayOf(R.id.t0,R.id.t1,R.id.t2)[i]
  visible(clockId,!small)
  val clock=SpannableString(l.start+"\n"+kind)
  clock.setSpan(StyleSpan(Typeface.BOLD),0,5,33)
  if(kind.isNotEmpty())clock.setSpan(RelativeSizeSpan(.78f),6,clock.length,33)
  text(clockId,clock,tone);size(clockId,font)
  text(view,if(small)l.start+"  "+l.short else l.short)
  size(view,font)
  val note=intArrayOf(R.id.note0,R.id.note1,R.id.note2)[i]
  val audience=if(l.sub>0)l.sub.toString()+" п/г" else "Все"
  val detail=listOfNotNull(if(!showRoom)l.room else null,audience,if(!small)l.teacher else null).filter{it.isNotBlank()}.joinToString("  ·  ")
  text(note,detail,p.muted);size(note,if(compact)10.5f else 11.5f)
  visible(intArrayOf(R.id.badge0,R.id.badge1,R.id.badge2)[i],showRoom)
  paint(intArrayOf(R.id.pill0,R.id.pill1,R.id.pill2)[i],tone,14)
  val place=intArrayOf(R.id.place0,R.id.place1,R.id.place2)[i]
  text(place,l.room,tone);size(place,11f)
 }
 val status=state(opt.group)
 text(R.id.status,if(small)date.fmt("EEE, d MMM") else if(status.startsWith("Проверено"))"Обновлено в "+status.takeLast(5) else status,p.muted)
 open(R.id.status)
 visible(R.id.more,!small||pages>1)
 if(pages>1){
  text(R.id.more,if(small)"›" else if(page+1==pages)"В начало   ↺" else "Ещё "+(remaining.size-(page+1)*n)+"   ›",p.ac)
  act(R.id.more,"more")
 }else{
  text(R.id.more,"Все пары  ›",p.ac);open(R.id.more)
 }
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
 override fun onDeleted(c:Context,ids:IntArray){for(id in ids)c.prefs().edit().remove("opt$id").remove("date$id").remove("page$id").remove("pageDate$id").apply()}
 override fun onDisabled(c:Context){
  c.transition(true)
  val jobs=c.getSystemService(JobScheduler::class.java)
  jobs.cancel(PERIODIC);jobs.cancel(ONCE)
 }
 override fun onReceive(c:Context,i:Intent){
  when(i.action){
   c.packageName+".day",c.packageName+".more",c.packageName+".refresh"->{
    val parts=i.data?.pathSegments?:return
    val id=parts.firstOrNull()?.toIntOrNull()?:return
    if(id !in c.widgets())return
    if(i.action!!.endsWith(".more")){
     c.prefs().edit().putString("pageDate$id",parts[1]).putInt("page$id",c.prefs().getInt("page$id",0)+1).apply()
     c.updateCard(id)
    }else if(i.action!!.endsWith(".refresh")){
     val status=RemoteViews(c.packageName,R.layout.widget)
     status.setTextViewText(R.id.status,"Обновление…")
     AppWidgetManager.getInstance(c).partiallyUpdateAppWidget(id,status)
     c.schedule(true)
    }
    else{
     c.prefs().edit().remove("page$id").putString("date$id",LocalDate.now().toString()+"/"+parts[1]).apply()
     c.updateCard(id)
    }
   }
   c.packageName+".transition",Intent.ACTION_BOOT_COMPLETED,Intent.ACTION_DATE_CHANGED,Intent.ACTION_TIME_CHANGED,Intent.ACTION_TIMEZONE_CHANGED,Intent.ACTION_MY_PACKAGE_REPLACED->{c.refreshWidgets();c.schedule()}
   else->super.onReceive(c,i)
  }
 }
}
