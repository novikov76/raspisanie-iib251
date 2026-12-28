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
 private var spinner:ImageView?=null
 private var manualSync=false
 private fun spin(){
  val icon=spinner?:return
  icon.clearAnimation()
  if(syncing&&animate&&section==0){
   icon.startAnimation(android.view.animation.RotateAnimation(0f,360f,1,.5f,1,.5f).apply{
    duration=720L;repeatCount=-1;interpolator=android.view.animation.LinearInterpolator()
   })
  }
  icon.contentDescription=if(syncing)"Обновление…" else "Обновить"
 }
 private var syncing=false
 private var request=0
 private var lastDay=LocalDate.now()
 private var lastMinute=nowTime()
 private val tick=object:Runnable{
  override fun run(){
   if(lastDay!=today&&day==lastDay)day=today
   if(section==0&&!editing&&(lastDay!=today||lastMinute!=nowTime())){
    data=table(opt.group)
    if(tab==0)draw(true)
   }
   lastDay=today;lastMinute=nowTime()
   window.decorView.postDelayed(this,60000L-System.currentTimeMillis()%60000L)
  }
 }
 override fun onResume(){
  super.onResume()
  if(!::opt.isInitialized)return
  tick.run();spin()
  if(!syncing&&!fresh(opt.group)&&!prefs().getBoolean("error"+opt.group,false))refresh(false)
 }
 override fun onPause(){
  window.decorView.removeCallbacks(tick)
  spinner?.clearAnimation()
  flush?.invoke()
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
  if(android.os.Build.VERSION.SDK_INT>=33)onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT){
   if(section!=0&&!configuring)changeSection(0) else finish()
  }
  configuring=intent.action==AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
  if(configuring)setResult(RESULT_CANCELED)
  val requested=if(configuring)intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1) else intent.getIntExtra("widget",0)
  if(requested!=0&&AppWidgetManager.getInstance(this).getAppWidgetInfo(requested)?.provider!=ComponentName(this,ScheduleWidget::class.java)){finish();return}
  id=requested
  editing=state?.getBoolean("editing")?: (configuring||intent.getBooleanExtra("edit",false))
  section=state?.getInt("section")?:if(editing)3 else 0
  tab=state?.getInt("tab")?:0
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
  out.putInt("section",section)
  out.putInt("tab",tab)
  out.putBoolean("editing",editing);out.putString("group",opt.group);out.putInt("sub",opt.sub)
  out.putString("theme",opt.theme);out.putInt("alpha",opt.alpha);out.putBoolean("light",opt.light);out.putString("day",day.toString())
 }
 private fun applyChoice(next:Choice){
  val change=opt.group!=next.group
  val themeChange=opt.theme!=next.theme||opt.light!=next.light
  opt=next
  if(change){request++;syncing=false;data=table(opt.group)}
  if(!configuring){opt.save(this,id);if(id>0)updateCard(id)}
  draw(themeChange||(!change&&section!=0))
  if(change&&!fresh(opt.group))refresh(false)
 }
 private fun refresh(manual:Boolean){
  if(syncing){if(manual){manualSync=true;notify("Уже обновляем…")};return}
  val name=opt.group
  val token=++request
  syncing=true;manualSync=manual;spin()
  io.execute{
   val ok=applicationContext.syncGroup(name)
   applicationContext.refreshWidgets()
   runOnUiThread{
    if(!isDestroyed&&!isFinishing&&opt.group==name&&request==token){
     syncing=false;spin();data=table(name);if(!editing&&section==0)draw(true)
     if(manualSync)notify(if(ok)"Расписание обновлено" else "Нет соединения. Сохранена прежняя копия")
    }
   }
   applicationContext.syncCatalog()
  }
 }
 private fun go(d:LocalDate){val dir=d.compareTo(day).coerceIn(-1,1);day=d;draw(direction=dir)}
 private var section=0
 private val library by lazy{Library(this)}
 private var filter=""
 private var category=""
 private var flush:(()->Unit)?=null
 private val motion get()=prefs().getInt("duration",200)
 private val animate get()=motion>0&&android.animation.ValueAnimator.areAnimatorsEnabled()
 private val feedback=View.OnTouchListener{item,event->
  val down=event.actionMasked==MotionEvent.ACTION_DOWN
  if(down&&prefs().getBoolean("haptic",false))item.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
  if((down||event.actionMasked==MotionEvent.ACTION_UP||event.actionMasked==MotionEvent.ACTION_CANCEL)&&animate){
   val scale=if(down).955f else 1f
   item.animate().scaleX(scale).scaleY(scale).setStartDelay(0).setDuration(if(down)60L else motion.toLong()).start()
  }
  false
 }
 private fun press(v:View){
  if(v.isClickable&&v !is EditText&&v !is SeekBar)v.setOnTouchListener(feedback)
  if(v is ViewGroup)for(i in 0 until v.childCount)press(v.getChildAt(i))
 }
 private fun changeSection(i:Int){
  val old=section
  section=i;editing=i==3
  if(old!=i){filter="";category=""}
  if(old==i&&i==0){day=today;tab=0}
  (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(window.decorView.windowToken,0)
  draw(direction=i.compareTo(old))
 }
 private fun field(hintText:String,value:String)=EditText(this).apply{
  setTextColor(p.fg);setHintTextColor(p.muted);hint=hintText;setText(value)
  background=shape(p.card,16,border);textSize=16f
  setPadding(dp(14),dp(10),dp(14),dp(10))
 }
 private fun EditText.watch(cb:()->Unit){
  addTextChangedListener(object:android.text.TextWatcher{
   override fun afterTextChanged(s:android.text.Editable?){cb()}
   override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
   override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}
  })
 }
 private fun newCategory(done:(String)->Unit){
  val input=field("Например, Физика","").apply{setSingleLine()}
  AlertDialog.Builder(this).setTitle("Новая категория").setView(input).setNegativeButton("Отмена",null)
   .setPositiveButton("Добавить"){_,_->val name=input.text.toString().trim().take(100)
    if(name.isNotEmpty()){library.addCategory(name);done(name)}
   }.show()
 }
 private fun collection(root:LinearLayout){
  val base=section==2
  val list=library.list(base)
  val head=root.box(row=true)
  head.glyph(if(base)R.drawable.ic_base else R.drawable.ic_note,ink(p.ac),if(base)"База" else "Заметки",back=p.ac)
  val name=head.box(gap=10,wt=1f)
  name.label(if(base)"База" else "Заметки",23,p.fg,true).typeface=Typeface.DEFAULT_BOLD
  name.label("Записей · "+list.size,13,p.muted)
  head.btn("+",true,size=24){editor(Entry(base=base,category=category),true)}.apply{width=dp(46);contentDescription="Создать запись"}
  val search=field(if(base)"Поиск по базе" else "Поиск по заметкам",filter).apply{setSingleLine();setSelection(text.length)}
  root.put(search,48,gap=18)
  if(base){
   val strip=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
   val chips=LinearLayout(this)
   strip.addView(chips)
   root.put(strip,gap=10)
   for(cat in listOf("")+library.categories())chips.btn(cat.ifEmpty{"Все"},cat==category,gap=if(cat=="")0 else 6,size=13){category=cat;draw()}
   chips.btn("+ Категория",gap=6,size=13){newCategory{category=it;draw()}}
   strip.post{if(category!="")strip.scrollTo((chips.getChildAt(library.categories().indexOf(category)+1)?.left?:0)-dp(12),0)}
  }
  val results=root.box(gap=4)
  fun show(){
   results.removeAllViews()
   val q=filter.trim()
   val found=list.filter{(category==""||category==it.category)&&(it.title.contains(q,true)||it.text.contains(q,true)||it.category.contains(q,true))}
   if(found.isEmpty()){
    val empty=results.box(gap=14,pad=23,bg=p.card)
    empty.label(if(q!="")"Ничего не найдено" else if(base)"Здесь будут материалы" else "Первая заметка",19,p.fg,true)
    empty.label(if(q!="")"Попробуйте другой запрос" else if(base)"Сохраняйте ссылки, определения и задания по категориям." else "Запишите задание или важную мысль. Текст сохранится автоматически.",14,p.muted,gap=8)
    if(q=="")empty.btn(if(base)"Добавить запись" else "Создать заметку",true,gap=16){editor(Entry(base=base,category=category),true)}
    if(list.isEmpty())results.btn("Перенести с сайта",gap=14){transferHelp()}
   }
   var limit=0
   fun batch(){
    val end=minOf(limit+24,found.size)
    for(i in limit until end){
     val item=found[i]
     val card=results.box(gap=11,pad=14,bg=p.card)
     val top=card.box(row=true)
     if(!base)top.label("●",15,color(item.color))
     top.label(item.title.ifBlank{"Без заголовка"},17,p.fg,true,if(base)0 else 8,1f).apply{maxLines=2;ellipsize=android.text.TextUtils.TruncateAt.END}
     if(!base)top.label(if(item.pinned)"★" else "☆",22,if(item.pinned)p.ac else p.muted,gap=6,h=36,center=true).apply{
      width=dp(40);contentDescription="Закрепить"
      setOnClickListener{library.save(item.copy(pinned=!item.pinned));draw()}
     }
     if(item.text.isNotBlank())card.label(item.text.take(500),14,p.muted,gap=5).apply{maxLines=3;ellipsize=android.text.TextUtils.TruncateAt.END}
     val at=java.text.SimpleDateFormat("dd.MM.yyyy  ·  HH:mm",ru).format(java.util.Date(item.updated))
     card.label((if(item.category!="")item.category+"    /    " else "")+at,12,p.ac,gap=10)
     card.setOnClickListener{editor(item,false)}
    }
    limit=end
    if(limit<found.size){
     val b=results.btn("Показать ещё",gap=12){}
     b.setOnClickListener{results.removeView(b);batch();press(results)}
    }
   }
   batch()
  }
  val update=Runnable{show();press(results)}
  search.watch{filter=search.text.toString();search.removeCallbacks(update);search.postDelayed(update,90)}
  show()
 }
 private fun editor(original:Entry,new:Boolean){
  val dialog=Dialog(this,if(Color.luminance(p.bg)>.5)android.R.style.Theme_Material_Light_Dialog_NoActionBar else android.R.style.Theme_Material_Dialog_NoActionBar)
  val container=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;background=shape(p.bg,22);setPadding(dp(15),dp(16),dp(15),dp(16))}
  val head=container.box(row=true)
  val status=head.label(if(new)"Новая запись" else "Сохранено",13,p.muted,wt=1f)
  val remove=head.btn("Удалить",size=13){}
  head.btn("Готово",true,gap=6,size=13){dialog.dismiss()}
  val title=field("Заголовок",original.title).apply{setSingleLine();typeface=Typeface.DEFAULT_BOLD}
  val body=field("Текст",original.text).apply{gravity=Gravity.TOP;minLines=4;maxLines=10;setHorizontallyScrolling(false)}
  container.put(title,50,gap=14)
  var item=original
  var deleted=false
  var dirty=false
  var savedOnce=false
  fun commit(){
   if(deleted||!dirty)return
   item=item.copy(title=title.text.toString(),text=body.text.toString(),updated=System.currentTimeMillis())
   if(item.title.isNotBlank()||item.text.isNotBlank()||!new||savedOnce){
    library.save(item);savedOnce=true;status.text="Сохранено"
   }else status.text="Новая запись"
   dirty=false
  }
  val autosave=Runnable{commit()}
  fun touch(){dirty=true;status.text="Сохранение…";title.removeCallbacks(autosave);title.postDelayed(autosave,340)}
  flush={commit()}
  title.watch{touch()};body.watch{touch()}
  if(item.base){
   val cat=container.btn(item.category.ifBlank{"Без категории"}+"  ⌄",gap=8){}
   fun update(value:String){item=item.copy(category=value);cat.text=value.ifBlank{"Без категории"}+"  ⌄";touch()}
   cat.setOnClickListener{
    val all=listOf("Без категории")+library.categories()+"+ Категория"
    AlertDialog.Builder(this).setItems(all.toTypedArray()){_,pos->when(pos){
     0->update("");all.lastIndex->newCategory{update(it)};else->update(all[pos])
    }}.show()
   }
  }else{
   val colors=container.box(row=true,gap=7)
   fun paletteRow(){
    colors.removeAllViews()
    for(hex in listOf("#5b7fff","#34d399","#fb923c","#f87171","#a78bfa","#facc15")){
     colors.label(if(item.color==hex)"◉" else "●",22,color(hex),wt=1f,h=40,center=true).setOnClickListener{item=item.copy(color=hex);paletteRow();touch()}
    }
    colors.label(if(item.pinned)"★" else "☆",24,p.ac,wt=1f,h=40,center=true).setOnClickListener{item=item.copy(pinned=!item.pinned);paletteRow();touch()}
   }
   paletteRow()
  }
  container.put(body,wrap,gap=8)
  remove.setOnClickListener{
   commit()
   if(new&&!savedOnce){dialog.dismiss();return@setOnClickListener}
   AlertDialog.Builder(this).setMessage("Удалить запись?").setNegativeButton("Отмена",null).setPositiveButton("Удалить"){_,_->
    deleted=true;library.delete(item);dialog.dismiss()
    val shell=scroll?.parent as? FrameLayout?:return@setPositiveButton
    val undo=TextView(this).apply{text="Запись удалена    ·    Отменить";textSize=14f;gravity=Gravity.CENTER;setTextColor(ink(p.ac));background=shape(p.ac,17);elevation=dp(10).toFloat()}
    shell.addView(undo,FrameLayout.LayoutParams(dp(270),dp(50),Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply{bottomMargin=dp(130)})
    undo.setOnClickListener{library.save(item);draw(true)}
    undo.postDelayed({shell.removeView(undo)},5000)
   }.show()
  }
  dialog.setOnDismissListener{title.removeCallbacks(autosave);commit();flush=null;if(!isFinishing&&!isDestroyed)draw(true)}
  val sheet=ScrollView(this);sheet.addView(container);dialog.setContentView(sheet)
  dialog.window?.apply{setBackgroundDrawableResource(android.R.color.transparent);setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)}
  press(container);dialog.show()
  dialog.window?.setLayout(minOf(resources.displayMetrics.widthPixels-dp(20),dp(560)),wrap)
  if(new){
   dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
   val input=if(original.title.isBlank())title else body
   input.requestFocus()
   input.post{(getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(input,0)}
  }
 }
 private fun transferHelp(){
  AlertDialog.Builder(this).setTitle("Перенос записей").setMessage("На сайте в настройках нажмите «Скачать заметки и базу». Вернитесь сюда и выберите сохранённый JSON. Добавятся избранные группы и новые записи без замены существующих. Дальше копии хранятся отдельно.")
   .setNeutralButton("На сайт"){_,_->startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(SITE+"settings.html#transfer")))}
   .setPositiveButton("Выбрать файл"){_,_->startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)},11)}.show()
 }
 private var tab=0
 private var scroll:ScrollView?=null
 private val border get()=tint(p.fg,10)
 private fun mix(c:Int,d:Int,f:Float)=Color.rgb(
  (Color.red(c)*(1-f)+Color.red(d)*f).toInt(),
  (Color.green(c)*(1-f)+Color.green(d)*f).toInt(),
  (Color.blue(c)*(1-f)+Color.blue(d)*f).toInt())
 private fun LinearLayout.glyph(icon:Int,color:Int,description:String,side:Int=44,gap:Int=0,back:Int?=null,action:(()->Unit)?=null):ImageView{
  val v=ImageView(this@Main).apply{
   setImageResource(icon);setColorFilter(color);contentDescription=description
   if(back!=null){background=shape(back,15,border);setPadding(dp(11),dp(11),dp(11),dp(11))}
   if(action!=null)setOnClickListener{action()}
  }
  put(v,side,gap=gap,width=dp(side));return v
 }
 private var lastSection=-1
 private var lastTab=-1
 private var lightMode:Boolean?=null
 private fun highlight(v:View,from:Int,to:Int,c:Int,r:Int){
  val parent=v.parent as LinearLayout
  val track=parent.background
  val pill=shape(c,r)
  val initialIndex=if(animate&&from>=0)from else to
  val layer=object:GradientDrawable(){
   var index=initialIndex.toFloat()
   override fun draw(canvas:Canvas){
    track.bounds=bounds
    track.draw(canvas)
    val left=parent.paddingLeft+(index*v.width).toInt()
    pill.setBounds(left,v.top,left+v.width,v.bottom)
    pill.draw(canvas)
   }
  }
  parent.background=layer
  if(initialIndex!=to)parent.postOnAnimation{
   if(parent.isAttachedToWindow)android.animation.ValueAnimator.ofFloat(initialIndex.toFloat(),to.toFloat()).apply{
    duration=motion.toLong();interpolator=android.view.animation.DecelerateInterpolator()
    addUpdateListener{layer.index=it.animatedValue as Float;parent.invalidate()}
    start()
   }
  }
 }
 private fun draw(keep:Boolean=false,direction:Int=0){
  val previous=if(animate&&lightMode!=null&&lightMode!=opt.light)scroll?.parent as? FrameLayout else null
  lightMode=opt.light
  spinner?.clearAnimation();spinner=null
  val y=if(keep)scroll?.scrollY?:0 else 0
  p=palette(opt)
  window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(p.bg))
  window.decorView.systemUiVisibility=if(Color.luminance(p.bg)>.45)View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
  val shell=FrameLayout(this).apply{setBackgroundColor(p.bg)}
  val page=ScrollView(this).apply{isFillViewport=true;isVerticalScrollBarEnabled=false;clipToPadding=false}
  scroll=page
  shell.addView(page,FrameLayout.LayoutParams(fill,fill))
  val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
  page.addView(root,FrameLayout.LayoutParams(fill,wrap))
  val side=maxOf(dp(16),(resources.displayMetrics.widthPixels-dp(620))/2)
  val nav=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(dp(5),dp(5),dp(5),dp(5));background=shape(mix(p.card,p.bg,.14f),27,border);elevation=dp(5).toFloat()}
  val bar=FrameLayout.LayoutParams(fill,dp(65),Gravity.BOTTOM)
  val shade=View(this).apply{
   background=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(tint(p.bg,0),p.bg,p.bg,p.bg))
  }
  if(!configuring)shell.addView(shade,FrameLayout.LayoutParams(fill,dp(106),Gravity.BOTTOM))
  fun layout(top:Int,bottom:Int,left:Int=0,right:Int=0){
   page.clipToPadding=true
   page.setPadding(0,top,0,bottom+dp(if(configuring)0 else 84))
   root.setPadding(side+left,dp(18),side+right,dp(24))
   if(!configuring)shade.layoutParams=FrameLayout.LayoutParams(fill,dp(106)+bottom,Gravity.BOTTOM)
   bar.setMargins(side+left,0,side+right,bottom+dp(12))
  }
  layout(0,0)
  if(android.os.Build.VERSION.SDK_INT>=35)shell.setOnApplyWindowInsetsListener{_,insets->
   val b=insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
   layout(b.top,b.bottom,b.left,b.right)
   if(!configuring)nav.layoutParams=bar
   insets
  }
  if(editing)settings(root) else if(section==0)agenda(root,y) else collection(root)
  if(!configuring){
   val icons=listOf(R.drawable.ic_calendar,R.drawable.ic_note,R.drawable.ic_base,R.drawable.ic_settings)
   listOf("Расписание","Заметки","База","Настройки").forEachIndexed{i,title->
    val selected=i==section
    val item=nav.box(wt=1f)
    item.gravity=Gravity.CENTER
    if(selected)highlight(item,lastSection,i,mix(p.card,p.fg,.085f),21)
    val color=if(selected)p.ac else p.muted
    item.put(ImageView(this).apply{setImageResource(icons[i]);setColorFilter(color)},22,gap=6,width=dp(22))
    item.label(title,11,color,true,h=23,center=true).apply{maxLines=1;setAutoSizeTextTypeUniformWithConfiguration(8,11,1,android.util.TypedValue.COMPLEX_UNIT_SP)}
    item.setPadding(0,0,0,dp(4))
    item.setOnClickListener{changeSection(i)}
   }
   shell.addView(nav,bar)
  }
  press(shell)
  lastSection=section;lastTab=tab
  setContentView(shell)
  spin()
  if(previous!=null){
   val decor=window.decorView as ViewGroup
   decor.overlay.add(previous)
   previous.animate().alpha(0f).setDuration(motion.toLong()).withEndAction{decor.overlay.remove(previous)}.start()
  }
  if(animate&&!keep){
   val content=if(section==0&&root.childCount>3)3 else 0
   for(i in content until minOf(content+7,root.childCount)){
    val view=root.getChildAt(i)
    view.alpha=.15f
    view.translationY=if(direction==0)dp(8).toFloat() else 0f
    view.translationX=direction*dp(35).toFloat()
    view.animate().alpha(1f).translationY(0f).translationX(0f).setStartDelay((i-content)*14L).setDuration(motion.toLong()).setInterpolator(android.view.animation.DecelerateInterpolator(1.7f)).start()
   }
  }
  if(keep)page.post{page.scrollTo(0,y)}
 }
 private fun header(root:LinearLayout){
  val top=root.box(row=true)
  top.glyph(R.drawable.ic_calendar,ink(p.ac),"Выбрать дату",back=p.ac){picker()}
  val name=top.box(gap=10,wt=1f)
  val title=name.box(row=true)
  title.label(opt.group,23,p.fg,true).apply{
   typeface=Typeface.DEFAULT_BOLD;letterSpacing=-.035f;maxLines=1
   maxWidth=dp((resources.configuration.screenWidthDp-222).coerceAtLeast(92))
   setAutoSizeTextTypeUniformWithConfiguration(13,23,1,android.util.TypedValue.COMPLEX_UNIT_SP)
  }
  title.glyph(R.drawable.ic_chevron,p.ac,"Выбрать группу",18,4)
  name.label(day.fmt("d MMMM yyyy")+" г.",13,p.muted).apply{maxLines=1}
  name.setOnClickListener{groupsDialog()}
  top.glyph(if(opt.light)R.drawable.ic_sun else R.drawable.ic_moon,p.fg,"Сменить тему",back=p.card){applyChoice(opt.copy(light=!opt.light))}
  spinner=top.glyph(R.drawable.ic_refresh,p.fg,"Обновить",gap=9,back=p.card){refresh(true)}
 }
 private fun subgroups(root:LinearLayout){
  val subs=data?.subs.orEmpty()
  if(subs.isEmpty())return
  val row=root.box(row=true,gap=10)
  row.label("Подгруппа",13,p.muted,true,wt=1f)
  for(i in listOf(0)+subs){
   val selected=opt.sub==i
   val b=row.label(if(i==0)if(subs.size==2)"Обе" else "Все" else "$i-я",14,if(selected)p.ac else p.muted,true,6,h=41,center=true)
   val padding=dp(if(subs.size>2||resources.configuration.screenWidthDp<350)10 else 16)
   b.setPadding(padding,0,padding,0)
   b.background=shape(if(selected)mix(p.card,p.ac,.11f) else p.card,15,if(selected)p.ac else border)
   b.setOnClickListener{applyChoice(opt.copy(sub=i))}
  }
 }
 private fun picker(){
  DatePickerDialog(this,{_,y,m,d->tab=0;go(LocalDate.of(y,m+1,d))},day.year,day.monthValue-1,day.dayOfMonth).show()
 }
 private fun lesson(root:LinearLayout,l:Lesson,date:LocalDate){
  val current=date==today&&nowTime()>=l.start&&nowTime()<l.end
  val tone=if(l.sub==2)if(opt.light)color("006c66") else color("78dcd3") else p.ac
  val card=root.box(gap=10,pad=15)
  card.background=shape(p.card,20,if(current)p.ac else border)
  card.setOnClickListener{editor(Entry(title=l.short+" · "+date.fmt("d MMM")),true)}
  val info=card.box(row=true)
  info.label(l.start+" – "+l.end,16,p.ac,true,wt=1f)
  val chip=info.label(if(l.sub==0)"Вся группа" else l.sub.toString()+"-я подгруппа",12,if(l.sub==0)p.muted else tone,true)
  if(l.sub>0){chip.background=shape(tint(tone,12),9);chip.setPadding(dp(8),dp(3),dp(8),dp(3))}
  card.label(l.name,17,p.fg,true,8).typeface=Typeface.DEFAULT_BOLD
  val details=card.box(row=true,gap=9)
  if(l.teacher.isNotEmpty()){details.glyph(R.drawable.ic_person,p.muted,"Преподаватель",15);details.label(l.teacher,13,p.muted,gap=5,wt=1f)}
  if(l.room.isNotEmpty()){details.glyph(R.drawable.ic_pin,p.muted,"Место",15,4);details.label(l.room,13,p.fg,true,4).maxWidth=dp(126)}
  val foot=card.box(row=true,gap=10)
  if(l.kind.isNotEmpty()){
   val tag=foot.label(l.kind+(if(current)"   ·   Сейчас" else ""),12,tone,true)
   tag.background=shape(tint(tone,10),9);tag.setPadding(dp(9),dp(4),dp(9),dp(4))
  }
  foot.label("Задание  +",12,p.ac,true,gap=6,wt=1f).apply{gravity=Gravity.END or Gravity.CENTER_VERTICAL}
 }
 private fun week(root:LinearLayout){
  val controls=root.box(row=true,gap=14)
  controls.btn("‹",size=22){go(day.minusWeeks(1))}
  controls.label(day.monday().fmt("d MMM")+" — "+day.monday().plusDays(6).fmt("d MMM"),16,p.fg,true,wt=1f,h=44,center=true).setOnClickListener{picker()}
  controls.btn("›",size=22){go(day.plusWeeks(1))}
  if(day.monday()!=today.monday())root.btn("Текущая неделя",gap=8){go(today)}
  for(i in 0L..6L){
   val d=day.monday().plusDays(i)
   val rows=data?.rows(d,opt.sub).orEmpty()
   val label=root.label(d.fmt("EEEE, d MMMM").replaceFirstChar{it.uppercase()}+"   ›",16,if(d==today)p.ac else p.fg,true,14,h=32)
   label.setOnClickListener{tab=0;go(d)}
   if(rows.isEmpty())root.label(if(data?.days?.containsKey(d)==true)"Пар нет" else "Нет данных",13,p.muted)
   else rows.forEach{lesson(root,it,d)}
  }
 }
 private fun year(root:LinearLayout,restore:Int){
  val y=if(day>=LocalDate.of(day.year,9,1).monday())day.year else day.year-1
  val start=LocalDate.of(y,9,1).monday()
  val end=LocalDate.of(y+1,9,1).monday()
  val controls=root.box(row=true,gap=16)
  controls.label("$y / "+(y+1),17,p.fg,true,wt=1f)
  controls.btn("Текущая неделя",size=13){tab=1;go(today)}
  root.btn("Открыть на сайте  ↗",gap=10){openSite()}
  val weeks=generateSequence(start){it.plusWeeks(1)}.takeWhile{it<end}.toList()
  val chosen=day.monday()
  fun addWeek(d:LocalDate){
   val count=(0L..6L).count{data?.rows(d.plusDays(it),opt.sub)?.isNotEmpty()==true}
   val known=(0L..6L).all{data?.days?.containsKey(d.plusDays(it))==true}
   val item=root.box(row=true,gap=8,pad=12,bg=p.card)
   val accent=d==chosen
   if(accent)item.background=shape(p.card,20,p.ac)
   val num=item.label((weeks.indexOf(d)+1).toString(),16,if(accent)ink(p.ac) else p.ac,true,h=40,center=true)
   num.width=dp(40);num.background=shape(if(accent)p.ac else tint(p.ac,12),12)
   val line=item.box(gap=12,wt=1f)
   line.label(d.fmt("d MMM")+" — "+d.plusDays(6).fmt("d MMM"),15,p.fg,true)
   line.label(if(count>0)"Дней с занятиями · $count" else if(known)"Пар нет" else "Нет данных",12,p.muted)
   item.label("›",21,p.ac)
   item.setOnClickListener{tab=1;go(d)}
   item.setOnTouchListener(feedback)
  }
  if(chosen in weeks){root.label("Выбранная неделя",13,p.muted,true,14);addWeek(chosen)}
  root.label("Все недели",13,p.muted,true,16)
  // Build distant rows only as the viewport approaches them.
  var rendered=0
  fun nextWeeks(){
   val endIndex=minOf(weeks.size,rendered+12)
   while(rendered<endIndex)addWeek(weeks[rendered++])
  }
  do{nextWeeks()}while(rendered<weeks.size&&dp(rendered*68)<restore+resources.displayMetrics.heightPixels)
  val page=scroll?:return
  page.setOnScrollChangeListener{_,_,y,_,_->
   if(rendered<weeks.size&&y+page.height+dp(380)>=root.height)nextWeeks()
  }
 }
 private fun agenda(root:LinearLayout,restore:Int){
  header(root)
  val tabs=root.box(row=true,gap=18,pad=4)
  tabs.background=shape(p.card,18,border)
  listOf("Сегодня","Неделя","Весь год").forEachIndexed{i,title->
   val selected=tab==i
   val item=tabs.label(if(i==0&&day!=today&&selected)day.fmt("d MMM") else title,14,if(selected)ink(p.ac) else p.muted,true,wt=1f,h=40,center=true)
   if(selected)highlight(item,if(lastSection==0)lastTab else -1,i,p.ac,14)
   item.setOnClickListener{val dir=i.compareTo(tab);tab=i;if(i==0)day=today;draw(direction=dir)}
  }
  subgroups(root)
  if(tab==1){week(root);return}
  if(tab==2){year(root,restore);return}
  val rail=root.box(row=true,gap=10)
  for(i in 0..6){
   val date=day.monday().plusDays(i.toLong())
   val chosen=date==day
   val color=if(chosen)ink(p.ac) else if(date==today||i>=5)p.ac else p.fg
   val cell=rail.box(gap=if(i==0)0 else 4,wt=1f)
   if(chosen)cell.background=shape(p.ac,16)
   cell.label(listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")[i],12,if(chosen)color else p.muted,true,h=25,center=true)
   cell.label(date.dayOfMonth.toString(),17,color,true,h=22,center=true).typeface=Typeface.DEFAULT_BOLD
   cell.label(if(data?.rows(date,opt.sub)?.isNotEmpty()==true)"•" else "",14,if(chosen)color else p.muted,h=16,center=true)
   cell.setOnClickListener{go(date)}
  }
  val rows=data?.rows(day,opt.sub).orEmpty()
  val known=data?.days?.containsKey(day)==true
  val clock=nowTime()
  val next=rows.firstOrNull{day==today&&it.end>clock}
  val hero=root.box(gap=14,pad=21)
  hero.background=object:GradientDrawable(GradientDrawable.Orientation.TL_BR,intArrayOf(p.ac,mix(p.ac,Color.WHITE,.2f))){
   override fun draw(canvas:Canvas){
    super.draw(canvas)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{style=Paint.Style.STROKE}
    for(i in 0..2){
     paint.color=tint(Color.WHITE,24-i*7);paint.strokeWidth=dp(12+i*2).toFloat()
     canvas.drawCircle(bounds.width()-dp(12).toFloat(),dp(26).toFloat(),dp(68+14*i).toFloat(),paint)
    }
   }
  }.apply{cornerRadius=dp(25).toFloat()}
  hero.clipToOutline=true
  val on=ink(p.ac)
  hero.label(day.fmt("EEE, d MMMM").uppercase(ru),11,on,true).letterSpacing=.08f
  val label=when{
   !known->"Нет данных"
   rows.isEmpty()->"Пар нет"
   next!=null->(if(next.start<=clock)"Сейчас" else "Дальше")+"  ·  "+next.start
   day==today->"Пары закончились"
   else->when(val count=rows.distinctBy{it.slot}.size){1->"1 пара";in 2..4->"$count пары";else->"$count пар"}
  }
  hero.label(label,26,on,true,6).apply{typeface=Typeface.DEFAULT_BOLD;letterSpacing=-.035f}
  if(next!=null)hero.label(rows.filter{it.slot==next.slot}.joinToString("\n"){it.short+"  ·  "+it.room},14,on,gap=6)
  else if(rows.isEmpty()){
   val later=data?.upcoming(day,opt.sub)
   val last=data?.days?.keys?.lastOrNull{it<day&&data!!.rows(it,opt.sub).isNotEmpty()}
   val target=later?:last
   if(target!=null){
    hero.label((if(later!=null)"Следующая пара" else "Последняя пара")+"  ·  "+target.fmt("d MMM")+"   →",15,on,true,6)
    hero.setOnClickListener{go(target)}
   }else hero.label("Проверить обновления  ↻",15,on,gap=6).setOnClickListener{refresh(true)}
  }else hero.label(rows.first().start+" – "+rows.last().end+"    ·    "+opt.title,14,on,gap=6)
  rows.forEach{lesson(root,it,day)}
  if(day!=today)root.btn("Вернуться к текущей дате",gap=14){go(today)}
  root.label(state(opt.group),12,p.muted,gap=24,center=true)
 }
 private fun openSite(){
  val url=Uri.parse(SITE).buildUpon().appendQueryParameter("group",opt.group).appendQueryParameter("week",day.monday().toString()).appendQueryParameter("preview","1").appendQueryParameter("sub",opt.sub.toString()).build()
  runCatching{startActivity(Intent(Intent.ACTION_VIEW,url))}.onFailure{notify("Браузер недоступен")}
 }
 private fun groupsDialog(){
  val catalog=groups().associateBy{it.name}
  val favorites=library.groups("stars").toMutableList()
  val recent=library.groups("recent").ifEmpty{listOf(opt.group)}
  val dialog=Dialog(this,android.R.style.Theme_Material_Dialog_NoActionBar)
  val content=LinearLayout(this).apply{
   orientation=LinearLayout.VERTICAL;background=shape(p.bg,24)
   setPadding(dp(16),dp(14),dp(16),dp(12))
  }
  val head=content.box(row=true)
  head.label("Учебная группа",20,p.fg,true,wt=1f)
  head.btn("Готово",size=13){dialog.dismiss()}
  val search=field("Группа, например ииб251","").apply{setSingleLine()}
  content.put(search,48,gap=12)
  val strip=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false}
  val chips=LinearLayout(this);strip.addView(chips);content.put(strip,46,gap=10)
  val items=ListView(this).apply{divider=null;isVerticalScrollBarEnabled=false}
  content.addView(items,LinearLayout.LayoutParams(fill,0,1f))
  var course="Все"
  val rows=mutableListOf<String>()
  fun normalize(v:String)=v.lowercase().replace("-","").replace(" ","")
  fun populate(){
   val q=normalize(search.text.toString())
   rows.clear()
   fun add(title:String,names:List<String>){
    if(names.isNotEmpty()){rows.add(title);rows.addAll(names)}
   }
   if(q.isEmpty()&&course=="Все"){
    add("Избранное",favorites.filter{it in catalog})
    add("Недавние",recent.filter{it in catalog})
   }
   add(if(q.isEmpty())"Все группы" else "Результаты",catalog.values.filter{
    (course=="Все"||course==it.subtitle.substringBefore(" "))&&normalize(it.name).contains(q)
   }.map{it.name})
   if(rows.isEmpty())rows.add("Группа не найдена")
  }
  populate()
  val adapter=object:BaseAdapter(){
   override fun getCount()=rows.size
   override fun getItem(i:Int)=rows[i]
   override fun getItemId(i:Int)=i.toLong()
   override fun getViewTypeCount()=2
   override fun getItemViewType(i:Int)=if(rows[i] in catalog)1 else 0
   override fun getView(i:Int,old:View?,parent:ViewGroup):View{
    val name=rows[i]
    val group=catalog[name]?:return (old as? TextView?:TextView(this@Main)).apply{
     text=name;textSize=13f;setTextColor(p.ac);setPadding(dp(8),dp(15),0,dp(6))
    }
    val row=old as? LinearLayout?:LinearLayout(this@Main).apply{
     gravity=Gravity.CENTER_VERTICAL;setPadding(dp(10),0,0,0)
     label("",16,p.fg,true,wt=1f,h=54)
     label("",12,p.muted)
     label("",24,p.ac,h=50,center=true).width=dp(50)
     setOnTouchListener(feedback)
    }
    row.background=if(opt.group==name)shape(p.card,16) else null
    (row.getChildAt(0) as TextView).text=name
    (row.getChildAt(1) as TextView).text=group.subtitle
    (row.getChildAt(2) as TextView).apply{
     text=if(name in favorites)"★" else "☆"
     contentDescription=(if(name in favorites)"Убрать из избранного " else "В избранное ")+name
     setOnClickListener{
      if(!favorites.remove(name))favorites.add(0,name)
      library.setGroups("stars",favorites)
      populate();notifyDataSetChanged()
     }
     setOnTouchListener(feedback)
    }
    row.setOnClickListener{
     library.setGroups("recent",(listOf(name)+recent).distinct().take(5))
     dialog.dismiss()
     applyChoice(opt.copy(group=name,sub=if(opt.group==name)opt.sub else 0))
    }
    return row
   }
  }
  items.adapter=adapter
  fun update(){populate();adapter.notifyDataSetChanged();items.setSelection(0)}
  fun filters(){
   chips.removeAllViews()
   for(c in listOf("Все")+catalog.values.map{it.subtitle.substringBefore(" ")}.distinct().sorted()){
    chips.btn(if(c=="Все"||c=="СПО")c else "$c курс",c==course,gap=if(c=="Все")0 else 6,size=13){
     course=c;filters();update()
    }
   }
   press(chips)
  }
  filters();search.watch{update()}
  search.imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
  search.setOnEditorActionListener{_,_,_->
   val first=rows.firstOrNull{it in catalog}
   if(first!=null){
    library.setGroups("recent",(listOf(first)+recent).distinct().take(5))
    dialog.dismiss()
    applyChoice(opt.copy(group=first,sub=if(opt.group==first)opt.sub else 0))
   }
   true
  }
  dialog.setContentView(content)
  dialog.window?.apply{
   setBackgroundDrawableResource(android.R.color.transparent)
   setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
   setGravity(Gravity.BOTTOM)
  }
  dialog.show()
  dialog.window?.setLayout(minOf(resources.displayMetrics.widthPixels,dp(560)),(resources.displayMetrics.heightPixels*.80f).toInt())
  if(animate){content.translationY=dp(45).toFloat();content.animate().translationY(0f).setDuration(motion.toLong()).start()}
 }
 private fun settings(root:LinearLayout){
  val head=root.box(row=true)
  if(!configuring)head.btn("‹",size=22){changeSection(0)}
  head.label(if(configuring||id>0)"Настройка виджета" else "Настройки",22,p.fg,true,10,1f)
  root.label("Пары  /  КузГТУ",13,p.muted,gap=5)
  root.btn("Группа     "+opt.group+"   ⌄",gap=12){groupsDialog()}
  subgroups(root)
  val example=data?.days?.keys?.firstOrNull{it>=day&&data!!.rows(it,opt.sub).isNotEmpty()}
   ?:data?.days?.keys?.lastOrNull{data!!.rows(it,opt.sub).isNotEmpty()}?:day
  val previewWidth=(resources.configuration.screenWidthDp-32).coerceIn(116,588)
  val sample=card(0,opt,data,example,previewWidth,182).apply(this,root)
  sample.importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
  root.put(sample,182,gap=18)
  if(configuring)root.btn("Сохранить виджет",true,gap=14){complete()}
  if(id==0)root.btn("Добавить на главный экран",true,gap=14){pin()}
  root.label("Потяни за края виджета на главном экране, чтобы изменить размер. В большом формате появится календарь.",13,p.muted,gap=10)
  root.label("Внешний вид",17,p.fg,true,18)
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
   override fun onProgressChanged(v:SeekBar,value:Int,fromUser:Boolean){opacity.text="Непрозрачность виджета   "+(value+30)+"%";sample.findViewById<ImageView>(R.id.background).imageAlpha=(value+30)*255/100}
   override fun onStartTrackingTouch(v:SeekBar){}
   override fun onStopTrackingTouch(v:SeekBar){applyChoice(opt.copy(alpha=v.progress+30))}
  })
  root.put(seek,44)
  root.btn("Импорт темы из JSON",gap=6){
   val request=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="*/*";addCategory(Intent.CATEGORY_OPENABLE)}
   startActivityForResult(request,10)
  }
  root.label("Для переноса цветов скачай тему в настройках сайта или виджета Windows.",13,p.muted,gap=9)
  root.label("Анимации",17,p.fg,true,18)
  val speeds=root.box(row=true,gap=10)
  for((n,t) in listOf(0 to "Выкл.",130 to "Быстро",200 to "Обычно",320 to "Плавно")){
   speeds.btn(t,motion==n,1f,if(n==0)0 else 4,12){prefs().edit().putInt("duration",n).apply();draw(true)}
  }
  val vibration=prefs().getBoolean("haptic",false)
  root.btn("Отклик при нажатии · "+if(vibration)"Вкл." else "Выкл.",gap=8){prefs().edit().putBoolean("haptic",!vibration).apply();draw(true)}
  if(!configuring){
   root.label("Заметки и база",17,p.fg,true,18)
   root.btn("Перенести с сайта",gap=10){transferHelp()}
   root.btn("Сохранить копию записей",gap=8){startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply{type="application/json";putExtra(Intent.EXTRA_TITLE,"pary-library.json")},12)}
   root.btn("Готово",gap=14){if(id>0)finish() else changeSection(0)}
  }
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
  if(resultCode!=RESULT_OK)return
  if(requestCode==11||requestCode==12){
   io.execute{
    val message=runCatching{
     if(requestCode==12){
      val raw=library.export()
      contentResolver.openOutputStream(uri,"wt")!!.bufferedWriter().use{it.write(raw)}
      "Копия сохранена"
     }else{
      val raw=contentResolver.openInputStream(uri)!!.bufferedReader().use{r->
       val out=StringBuilder();val buf=CharArray(8192)
       while(true){val n=r.read(buf);if(n<0)break;require(out.length+n<16000000);out.append(buf,0,n)}
       out.toString()
      }
      "Добавлено записей · "+library.merge(raw)
     }
    }.getOrElse{"Не удалось прочитать или сохранить записи"}
    runOnUiThread{if(!isDestroyed&&!isFinishing){notify(message);draw(true)}}
   }
   return
  }
  if(requestCode!=10)return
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
 override fun onBackPressed(){if(section!=0&&!configuring){changeSection(0)}else super.onBackPressed()}
}
