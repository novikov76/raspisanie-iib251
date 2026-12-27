package ru.kuzstudent.pary

import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONObject
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.io.File

const val HOME="ИИб-251"
const val SITE="https://nowicmisha2007-del.github.io/raspisanie-iib251/"
const val SOURCE="https://raw.githubusercontent.com/nowicmisha2007-del/raspisanie-iib251/main/data/"
val ru=Locale.forLanguageTag("ru-RU")
val starts=listOf("09:00","10:50","13:20","15:10","17:00","18:45","20:25")
val ends=listOf("10:35","12:25","14:55","16:45","18:35","20:20","22:00")
fun LocalDate.fmt(pattern:String)=format(DateTimeFormatter.ofPattern(pattern,ru))
fun LocalDate.monday()=minusDays(dayOfWeek.value-1L)
fun nowTime()=LocalTime.now().toString().take(5)
fun Context.prefs()=getSharedPreferences("pary",Context.MODE_PRIVATE)
private val groupName=Regex("[А-Яа-яЁё]{1,14}-[0-9]{3,5}")
fun valid(s:String)=groupName.matches(s)
data class Choice(val group:String=HOME,val sub:Int=0,val theme:String="Сакура",val alpha:Int=100,val light:Boolean=false){
 fun save(c:Context,id:Int){
  c.prefs().edit().remove("page$id").putString("opt$id",JSONObject().put("group",group).put("sub",sub).put("theme",theme).put("alpha",alpha).put("light",light).toString()).apply()
 }
 val title get()=group+if(sub>0)"  ·  $sub п/г" else ""
}
fun Context.choice(id:Int):Choice{
 val obj=JSONObject(prefs().getString("opt$id",prefs().getString("opt0","{}"))!!)
 return Choice(obj.optString("group",HOME),obj.optInt("sub"),obj.optString("theme","Сакура"),obj.optInt("alpha",100),obj.optBoolean("light"))
}
data class Palette(val bg:Int,val card:Int,val fg:Int,val ac:Int,val muted:Int,val dots:Int=ac,val today:Int=ac)
fun color(hex:String)=Color.parseColor("#"+hex.removePrefix("#").take(6))
fun imported(o:JSONObject):Palette{
 require(o.getInt("version")==1)
 val c=o.getJSONObject("colors")
 fun get(k:String)=color(c.getString(k))
 return Palette(get("bg"),get("card-hi"),get("txt"),get("acc"),get("mut"),get("dots"),get("today"))
}
private val builtIns=android.util.LruCache<Boolean,Map<String,Palette>>(2)
private fun Context.defaults(light:Boolean):Map<String,Palette>{
 builtIns.get(light)?.let{return it}
 val o=JSONObject(assets.open("palettes.js").bufferedReader().use{it.readText()}.substringAfter("window.Palettes=").substringBefore(";"))
 val out=linkedMapOf<String,Palette>()
 for(k in o.keys()){
  val v=o.getString(k).split(" ").map(::color)
  out[k]=if(light)Palette(color("f4f4fa"),Color.WHITE,color("19192b"),v[4],color("60637b"))
   else Palette(v[0],v[1],v[2],v[3],color("afb2c6"))
 }
 builtIns.put(light,out)
 return out
}
fun Context.palettes(light:Boolean):Map<String,Palette>{
 val out=defaults(light).toMutableMap()
 for((key,value) in prefs().all)if(key.startsWith("custom:"))runCatching{out[key.drop(7)]=imported(JSONObject(value.toString()))}
 return out
}
fun Context.palette(opt:Choice):Palette{
 val themes=defaults(opt.light)
 return themes[opt.theme]?:palettes(opt.light)[opt.theme]?:themes.values.first()
}
data class Lesson(val slot:Int,val sub:Int,val kind:String,val name:String,val teacher:String,val room:String){
 val start get()=starts[slot-1]
 val end get()=ends[slot-1]
 val details get()=listOf(teacher,room,if(sub>0)"$sub п/г" else "").filter{it.isNotBlank()}.joinToString("  ·  ")
 val short get()=when(name){
  "Информационные технологии в профессиональной деятельности"->"ИТ в проф. деятельности"
  "Информационные технологии и программирование"->"ИТ и программирование"
  "Теория информационных процессов и систем"->"Теория инф. процессов"
  "Дополнительные главы математики"->"Доп. главы математики"
  "Математическая логика и теория алгоритмов"->"Мат. логика и алгоритмы"
  else->name
 }
}
class Table(text:String,group:String){
 val days=sortedMapOf<LocalDate,List<Lesson>>()
 val subs:List<Int>
 init{
  val o=JSONObject(text)
  require(o.getString("name")==group)
  val arr=o.getJSONArray("lessons")
  val list=List(arr.length()){i->
   val a=arr.getJSONArray(i)
   Lesson(a.getInt(0),a.getInt(1),a.getString(2),a.getString(3),a.getString(4),a.getString(5)).also{require(it.slot in 1..7&&it.sub in 0..9)}
  }
  subs=list.map{it.sub}.filter{it>0}.distinct().sorted()
  val dates=o.getJSONObject("dates")
  for(k in dates.keys()){
   val d=dates.getJSONArray(k)
   days[LocalDate.parse(k)]=List(d.length()){list[d.getInt(it)]}.sortedBy{it.slot}
  }
  require(days.size>=7&&days.values.any{it.isNotEmpty()})
 }
 fun rows(day:LocalDate,sub:Int):List<Lesson>{
  val rows=days[day].orEmpty()
  return if(sub==0||rows.isEmpty())rows else rows.filter{it.sub==0||it.sub==sub}
 }
 fun upcoming(day:LocalDate,sub:Int)=days.keys.firstOrNull{it>day&&rows(it,sub).isNotEmpty()}
}
data class Group(val name:String,val subtitle:String)
fun parseGroups(s:String):List<Group>{
 val a=JSONArray(s)
 return List(a.length()){i->
  val o=a.getJSONObject(i)
  val n=o.getString("name");require(valid(n))
  Group(n,(if(o.optBoolean("spo"))"СПО  ·  " else "")+o.getInt("course")+" курс")
 }.sortedBy{it.name}.also{require(it.size>100&&it.any{g->g.name==HOME})}
}
private fun Context.disk(file:String)=AtomicFile(File(filesDir,file.substringAfterLast('/')))
private fun <T> Context.local(file:String,parse:(String)->T):T{
 return runCatching{parse(disk(file).readFully().decodeToString())}.getOrElse{
  parse(assets.open(file).bufferedReader().use{r->r.readText()})
 }
}
fun Context.groups()=local("groups.json",::parseGroups)
// Do not lock on the network worker while opening a day or resuming an activity.
private val schedules=android.util.LruCache<String,Table>(3)
fun Context.table(group:String):Table?{
 schedules.get(group)?.let{return it}
 if(!valid(group))return null
 val parsed=runCatching{local("groups/$group.json"){Table(it,group)}}.getOrNull()?:return null
 return synchronized(schedules){
  schedules.get(group)?:parsed.also{schedules.put(group,it)}
 }
}
private fun Context.fetch(path:String,check:(String)->Unit){
 val con=URL(SOURCE+Uri.encode(path,"/")).openConnection() as HttpURLConnection
 try{
  con.connectTimeout=9000;con.readTimeout=9000
  con.setRequestProperty("User-Agent","Pary-Android/1.1")
  require(con.responseCode==200)
  val data=con.inputStream.use{stream->
   val buf=ByteArray(8192);val out=java.io.ByteArrayOutputStream()
   while(true){val n=stream.read(buf);if(n<0)break;require(out.size()+n<1000000);out.write(buf,0,n)}
   out.toByteArray()
  }
  check(data.decodeToString())
  val file=disk(path);val stream=file.startWrite()
  try{stream.write(data);file.finishWrite(stream)}catch(e:Exception){file.failWrite(stream);throw e}
  prefs().edit().putLong("ok$path",System.currentTimeMillis()).apply()
 }finally{con.disconnect()}
}
@Synchronized fun Context.syncGroup(group:String):Boolean{
 if(!valid(group))return false
 val ok=runCatching{
  lateinit var updated:Table
  fetch("groups/$group.json"){updated=Table(it,group)}
  schedules.put(group,updated)
 }.isSuccess
 prefs().edit().putBoolean("error$group",!ok).apply()
 return ok
}
@Synchronized fun Context.syncCatalog(){
 if(System.currentTimeMillis()-prefs().getLong("okgroups.json",0)>86400000L)runCatching{fetch("groups.json"){parseGroups(it)}}
}
fun Context.fresh(group:String)=System.currentTimeMillis()-prefs().getLong("okgroups/$group.json",0)<10800000L
fun Context.state(group:String):String{
 val last=prefs().getLong("okgroups/$group.json",0)
 val label=if(last==0L)"Встроенная копия" else "Проверено "+Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("dd.MM · HH:mm"))
 return if(prefs().getBoolean("error$group",false))"Нет обновления · $label" else label
}
