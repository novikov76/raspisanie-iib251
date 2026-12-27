package ru.kuzstudent.pary

import android.app.*
import android.os.Bundle
import android.view.View
import android.widget.*
import java.time.LocalDate

/** No network or test framework dependency. Exercises the installed APK on Android. */
class Verify:Instrumentation(){
 override fun onCreate(args:Bundle?){super.onCreate(args);start()}
 override fun onStart(){
  val result=Bundle()
  try{
   val c=targetContext
   val groups=c.groups()
   check(groups.size>=300)
   var total=0
   for(g in groups){
    val t=checkNotNull(c.table(g.name)){g.name}
    total+=t.days.values.sumOf{it.size}
   }
   val table=c.table(HOME)!!
   val day=LocalDate.of(2026,12,14)
   if(day in table.days){
    check(table.rows(day,1).map{it.room}==listOf("3108","1302"))
    check(table.rows(day,2).map{it.room}==listOf("1310","1302"))
    check(table.rows(day,0).take(2).all{it.kind=="Лабораторная"})
    check(table.upcoming(day,0)==day.plusDays(1))
    val languages=c.table("ИСт-251")!!.rows(LocalDate.of(2026,9,2),0)
    check(languages.take(2).map{it.room}==listOf("0408","5502а"))
    check(3 in c.table("ПСб-261")!!.subs)
   }
   check(c.palettes(false).size>=16)
   val sizes=listOf(116 to 110,144 to 148,226 to 126,254 to 144,296 to 152,320 to 316,350 to 360,372 to 380)
   var count=0
   runOnMainSync{
    for((w,h) in sizes)for(d in listOf(day,day.plusDays(2),day.plusYears(3))){
     val content=c.card(243,Choice(),table,d,w,h)
     val host=FrameLayout(c)
     val view=content.apply(c,host)
     fun dimension(x:Int)=View.MeasureSpec.makeMeasureSpec((x*c.resources.displayMetrics.density).toInt(),View.MeasureSpec.EXACTLY)
     view.measure(dimension(w),dimension(h))
     view.layout(0,0,view.measuredWidth,view.measuredHeight)
     check((view.findViewById<View>(R.id.grid).visibility==View.VISIBLE)==(h>=290))
     check(view.findViewById<TextView>(R.id.r0).text.isNotBlank())
     check(view.findViewById<View>(R.id.status).bottom<=view.height)
     count++
    }
   }
   result.putString("result","OK groups="+groups.size+" lessons="+total+" layouts="+count)
   finish(Activity.RESULT_OK,result)
  }catch(t:Throwable){
   result.putString("failed",t.stackTraceToString().take(1000));finish(Activity.RESULT_CANCELED,result)
  }
 }
}
