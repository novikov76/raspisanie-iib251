package ru.kuzstudent.pary

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class Entry(val key:String=UUID.randomUUID().toString(),val base:Boolean=false,
 val title:String="",val text:String="",val color:String="#b9abff",val pinned:Boolean=false,
 val category:String="",val updated:Long=System.currentTimeMillis()){
 fun json()=JSONObject().put("id",key).put("title",title).put("text",text).put("color",color)
  .put("pinned",pinned).put("cat",category).put("updated",updated)
 companion object{
  private val validKey=Regex("[a-zA-Z0-9_-]{1,120}")
  private val validColor=Regex("#[0-9a-fA-F]{6}")
  fun parse(o:JSONObject,base:Boolean):Entry{
   val id=o.optString("id").takeIf{it.matches(validKey)}?:UUID.randomUUID().toString()
   val color=o.optString("color").takeIf{it.matches(validColor)}?:"#b9abff"
   return Entry(id,base,o.getString("title"),o.getString("text"),color,o.optBoolean("pinned"),
    o.optString("cat").take(100),o.optLong("updated",System.currentTimeMillis()))
  }
 }
}

class Library(c:Context,storeName:String="library1"){
 private val store=c.getSharedPreferences(storeName,Context.MODE_PRIVATE)
 fun groups(key:String)=store.getString(key,"").orEmpty().split(",").filter(::valid).distinct()
 fun setGroups(key:String,values:List<String>){store.edit().putString(key,values.joinToString(",")).apply()}
 private fun prefix(base:Boolean)=if(base)"b:" else "n:"
 fun categories()=store.getStringSet("categories",emptySet()).orEmpty().sorted()
 fun addCategory(name:String){store.edit().putStringSet("categories",categories().toSet()+name).apply()}
 fun list(base:Boolean):List<Entry> = store.all.entries.asSequence().filter{it.key.startsWith(prefix(base))}
  .map{Entry.parse(JSONObject(it.value as String),base)}
  .sortedWith(compareByDescending<Entry>{it.pinned}.thenByDescending{it.updated}).toList()
 fun save(e:Entry){
  store.edit().putString(prefix(e.base)+e.key,e.json().toString()).apply()
 }
 fun delete(e:Entry){store.edit().remove(prefix(e.base)+e.key).apply()}
 fun export():String{
  fun array(base:Boolean)=JSONArray().apply{list(base).forEach{put(it.json())}}
  return JSONObject().put("format","pary-library-v1").put("notes",array(false)).put("stars",JSONArray(groups("stars")))
   .put("base",JSONObject().put("items",array(true)).put("cats",JSONArray(categories()))).toString()
 }
 fun merge(raw:String):Int{
  val json=JSONObject(raw)
  require(json.getString("format")=="pary-library-v1")
  val base=json.getJSONObject("base")
  val categories=categories().toMutableSet()
  val cats=base.getJSONArray("cats")
  for(i in 0 until cats.length())categories+=cats.getString(i).take(100)
  val editor=store.edit()
  var count=0
  for(isBase in listOf(false,true)){
   val seen=list(isBase).associateBy{it.key}.toMutableMap()
   val arr=if(isBase)base.getJSONArray("items") else json.getJSONArray("notes")
   for(i in 0 until arr.length()){
    val entry=Entry.parse(arr.getJSONObject(i),isBase)
    if(entry.key in seen)continue
    if(isBase&&entry.category.isNotBlank())categories+=entry.category
    editor.putString(prefix(isBase)+entry.key,entry.json().toString())
    seen[entry.key]=entry;count++
   }
  }
  json.optJSONArray("stars")?.let{arr->
   val names=(groups("stars")+List(arr.length()){arr.optString(it)}.filter(::valid)).distinct()
   editor.putString("stars",names.joinToString(","))
  }
  editor.putStringSet("categories",categories).apply()
  return count
 }
}
