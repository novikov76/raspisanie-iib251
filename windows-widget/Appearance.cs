using System;
using System.IO;
using System.Text;
using System.Drawing;
using System.Windows.Forms;
using System.Linq;
using System.Collections.Generic;
using System.Runtime.InteropServices;
using System.Text.RegularExpressions;
using Map=System.Collections.Generic.Dictionary<string,object>;

partial class Update {
 [DllImport("user32.dll",CharSet=CharSet.Unicode)]
 static extern IntPtr FindWindow(string cls,string title);
 [DllImport("user32.dll")]
 static extern bool PostMessage(IntPtr h,int msg,IntPtr wp,IntPtr lp);
 static string profile {get{return Path.Combine(folder,"appearance.json");}}
 static readonly string[] keys={"bg","txt","mut","acc","card-hi","calendar","today","dots","g1","g2","g3"};
 static readonly string[] captions={"Фон","Текст","Подписи","Акцент","Выделение","Календарь","Сегодня","Отметки","1-я подгруппа","2-я подгруппа","3-я подгруппа"};
 static Dictionary<string,string> palettes;
 static Map cfg,colors;
 static Dictionary<string,string> legacy;
 static string GetValue(Map map,string name,string def){
  return map.ContainsKey(name)?Convert.ToString(map[name]):def;
 }
 static int Num(string k,int def,int lo,int hi){
  int n;return int.TryParse(GetValue(cfg,k,""),out n)?Math.Min(hi,Math.Max(lo,n)):def;
 }
 static bool Flag(string k){return GetValue(cfg,k,k=="wLock"?"False":"True")=="True";}
 static void Palette(string theme){
  var c=palettes[theme].Split(' ');
  cfg["theme"]=theme;
  bool light=GetValue(cfg,"mode","dark")=="light";
  string accent=light?c[4]:c[3],text=light?"19192b":c[2];
  string[] values={light?"ffffff":c[0],text,light?"60637b":"afb2c6",accent,light?"ececf6":c[1],text,accent,accent,accent,light?"08776f":"70e1d4",light?"aa3876":"ffafd3"};
  colors=new Map();
  for(int i=0;i<keys.Length;i++)colors[keys[i]]=cfg[keys[i]]="#"+values[i];
 }
 static void Defaults(bool light){
  cfg=new Map();cfg["mode"]=light?"light":"dark";Palette("Сирень");
 }
 static void ReadTheme(string path){
  if(new FileInfo(path).Length>50000)throw new FormatException();
  var data=json.Deserialize<Map>(File.ReadAllText(path));
  Map c=(Map)data["config"],palette=(Map)data["colors"];
  string mapped;
  if(legacy.TryGetValue(GetValue(c,"theme",""),out mapped))c["theme"]=mapped;
  if(GetValue(data,"version","")!="1"||!palettes.ContainsKey(GetValue(c,"theme","")))throw new FormatException();
  foreach(string key in keys){
   string hex=GetValue(palette,key,"");
   if(!Regex.IsMatch(hex,@"^#[a-fA-F0-9]{6}([0-9a-fA-F]{2})?$"))throw new FormatException();
   c[key]=palette[key]=hex.Substring(0,7);
  }
  cfg=c;colors=palette;
 }
 static string Export(){
  return json.Serialize(new {version=1,name="Windows · "+cfg["theme"],config=cfg,colors=colors});
 }
 static void Preview(){
  var ini=new StringBuilder("[style]\r\n");
  foreach(string k in keys)ini.AppendLine(k+"="+Convert.ToInt32(colors[k].ToString().Substring(1),16));
  foreach(string k in new[]{"wSize","wFont","wRows","wRadius","wOpacity"})ini.AppendLine(k+"="+Num(k,k=="wRows"?3:k=="wRadius"?24:100,0,150));
  foreach(string k in new[]{"wCalendar","wLock","wTeacher","wRoom"})ini.AppendLine(k+"="+(Flag(k)?1:0));
  var face=GetValue(cfg,"font","Segoe UI");
  if(!Regex.IsMatch(face,@"^[a-zA-Z0-9 -]{1,31}$"))face="Segoe UI";
  ini.AppendLine("font="+face);
  Store(Path.Combine(folder,"appearance.ini"),ini.ToString());
  PostMessage(FindWindow("IIB251ControllerV3",null),0x8000+31,IntPtr.Zero,IntPtr.Zero);
 }
 static int Appearance(bool light,bool check){
  using(var reader=new StreamReader(typeof(Update).Assembly.GetManifestResourceStream("palettes.js"))){
   string aliases=reader.ReadLine();
   legacy=json.Deserialize<Dictionary<string,string>>(aliases.Substring(aliases.IndexOf('{')).TrimEnd(';'));
   string js=reader.ReadToEnd();
   palettes=json.Deserialize<Dictionary<string,string>>(js.Substring(js.IndexOf('{')).Trim().TrimEnd(';'));
  }
  if(check){
   Defaults(false);
   foreach(string key in palettes.Keys)Palette(key);
   ReadTheme(Environment.GetCommandLineArgs()[2]);
   Console.WriteLine("Themes: "+palettes.Count+"; JSON: "+cfg["theme"]);
  }
  Application.EnableVisualStyles();
  if(!check)Defaults(light);
  if(!check&&File.Exists(profile))try{ReadTheme(profile);}catch{Defaults(light);}
  string old=Path.Combine(folder,"appearance.ini");
  string backup=File.Exists(old)?File.ReadAllText(old):"[style]\r\n";
  using(var form=new Form()){
   form.Text="Внешний вид · Расписание";form.Font=new Font("Segoe UI",10);
   form.StartPosition=FormStartPosition.CenterScreen;form.ClientSize=new Size(490,605);
   form.MinimizeBox=false;form.MaximizeBox=false;form.FormBorderStyle=FormBorderStyle.FixedDialog;
   var tabs=new TabControl{Left=12,Top=12,Width=466,Height=526};
   var general=new TabPage("Оформление");var palette=new TabPage("Цвета");
   tabs.TabPages.Add(general);tabs.TabPages.Add(palette);form.Controls.Add(tabs);
   bool busy=false;
   var refresh=new List<Action>();
   Action<Control,string,int> label=(parent,title,top)=>parent.Controls.Add(new Label{Text=title,Left=18,Top=top+5,Width=210,Height=25});
   Action redraw=delegate{busy=true;foreach(var fn in refresh)fn();busy=false;Preview();};
   var theme=new ComboBox{Left=230,Top=16,Width=205,DropDownStyle=ComboBoxStyle.DropDownList};
   theme.Items.AddRange(palettes.Keys.ToArray());general.Controls.Add(theme);label(general,"Тема",16);
   refresh.Add(()=>theme.SelectedItem=cfg["theme"]);
   theme.SelectedIndexChanged+=delegate{if(!busy){Palette(theme.Text);redraw();}};
   var mode=new CheckBox{Left=230,Top=51,Width=208,Text="Светлая палитра"};
   general.Controls.Add(mode);refresh.Add(()=>mode.Checked=GetValue(cfg,"mode","dark")=="light");
   mode.CheckedChanged+=delegate{if(!busy){cfg["mode"]=mode.Checked?"light":"dark";Palette(theme.Text);redraw();}};
   var face=new ComboBox{Left=230,Top=86,Width=205,DropDownStyle=ComboBoxStyle.DropDownList};
   face.Items.AddRange(FontFamily.Families.Select(f=>f.Name).ToArray());general.Controls.Add(face);label(general,"Шрифт",86);
   refresh.Add(()=>{face.SelectedItem=GetValue(cfg,"font","Segoe UI");if(face.SelectedIndex<0)face.SelectedItem="Segoe UI";});
   face.SelectedIndexChanged+=delegate{if(!busy){cfg["font"]=face.Text;Preview();}};
   int y=124;
   Action<string,string,int,int,int> number=(key,title,lo,hi,def)=>{
    label(general,title,y);var n=new NumericUpDown{Left=230,Top=y,Width=205,Minimum=lo,Maximum=hi,Increment=hi>40?5:1};
    general.Controls.Add(n);refresh.Add(()=>n.Value=Num(key,def,lo,hi));
    n.ValueChanged+=delegate{if(!busy){cfg[key]=(int)n.Value;Preview();}};y+=36;
   };
   number("wSize","Размер, %",75,150,100);number("wFont","Масштаб текста, %",85,115,100);
   number("wRadius","Скругление",0,32,24);number("wOpacity","Непрозрачность, %",30,100,100);number("wRows","Пар на экране",1,3,3);
   Action<string,string> toggle=(key,title)=>{
    var b=new CheckBox{Text=title,Left=18,Top=y,Width=415};
    general.Controls.Add(b);refresh.Add(()=>b.Checked=Flag(key));
    b.CheckedChanged+=delegate{if(!busy){cfg[key]=b.Checked;Preview();}};y+=30;
   };
   toggle("wCalendar","Календарь");toggle("wTeacher","Преподаватели");toggle("wRoom","Аудитории");toggle("wLock","Закрепить положение");
   general.Controls.Add(new Label{Text="Изменения видны на рабочем столе. Нажмите «Сохранить», чтобы оставить их.",Left=18,Top=433,Width=410,Height=57,ForeColor=Color.DimGray});
   for(int i=0;i<keys.Length;i++){
    string k=keys[i];label(palette,captions[i],14+41*i);
    var b=new Button{Left=230,Top=14+41*i,Width=205,Height=32,FlatStyle=FlatStyle.Flat};
    palette.Controls.Add(b);
    refresh.Add(()=>{b.Text=colors[k].ToString();b.BackColor=ColorTranslator.FromHtml(b.Text);b.ForeColor=b.BackColor.GetBrightness()>.53?Color.Black:Color.White;});
    b.Click+=delegate{using(var dialog=new ColorDialog{FullOpen=true,Color=b.BackColor}){
     if(dialog.ShowDialog()==DialogResult.OK){cfg[k]=colors[k]="#"+(dialog.Color.ToArgb()&0xffffff).ToString("X6");redraw();}
    }};
   }
   Func<string,int,Button> button=(title,x)=>{var b=new Button{Text=title,Left=x,Top=550,Width=106,Height=37};form.Controls.Add(b);return b;};
   button("Импорт",14).Click+=delegate{
    using(var d=new OpenFileDialog{Filter="Тема JSON|*.json"}){
     if(d.ShowDialog()==DialogResult.OK)try{ReadTheme(d.FileName);redraw();}catch{MessageBox.Show("Не удалось прочитать тему.");}
    }};
   button("Экспорт",128).Click+=delegate{
    using(var d=new SaveFileDialog{Filter="Тема JSON|*.json",FileName="schedule-theme.json"}){
     if(d.ShowDialog()==DialogResult.OK)File.WriteAllText(d.FileName,Export(),new UTF8Encoding(false));
    }};
   button("Сбросить",242).Click+=delegate{Defaults(light);redraw();};
   button("Сохранить",364).DialogResult=DialogResult.OK;
   busy=true;foreach(var fn in refresh)fn();busy=false;
   if(check){
    form.Opacity=0;form.ShowInTaskbar=false;
    form.Shown+=delegate{form.DialogResult=DialogResult.Cancel;};
    form.ShowDialog();
    return theme.Text==cfg["theme"].ToString()?0:9;
   }
   if(form.ShowDialog()==DialogResult.OK){Preview();Store(profile,Export());}
   else{Store(old,backup);PostMessage(FindWindow("IIB251ControllerV3",null),0x8000+31,IntPtr.Zero,IntPtr.Zero);}
  }
  return 4;
 }
}
