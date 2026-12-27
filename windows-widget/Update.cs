using System;
using System.Linq;
using System.Windows.Forms;
using System.Web.Script.Serialization;
using System.IO;
using System.Collections.Generic;
using System.Globalization;
using System.Net;
using System.Text;
using System.Text.RegularExpressions;

partial class Update {
 static readonly CultureInfo ru=CultureInfo.GetCultureInfo("ru-RU");
 static string folder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"IIB251Widget");
 static string cache=null;
 // Format: slot, subgroup (0 = common), type, subject, instructor, room.
 static readonly Regex Teacher=new Regex(@"(?:^|\s)([А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?)\s+([А-ЯЁ])\s*\.?\s*([А-ЯЁ])\.?(?=\s|$)");
 static readonly Regex GroupTag=new Regex(@"(?:^|\s|[-–—])\s*([1-9])\s*(?:п\s*/\s*г|подгруппа)(?=[\s,.:;–—-]|$)\.?",RegexOptions.IgnoreCase);
 static readonly Regex Kind=new Regex(@"^([Лл][Аа][Бб](?:ораторная)?|[Пп][Рр]|[Лл])(?:\.\s*|\s+|(?=[А-ЯЁ]))");
 static readonly Regex Place=new Regex(@"^(?:ауд\.?\s*)?(?:\d+[а-яёa-z]?(?:\s+лекционная)?|лыж/б)$",RegexOptions.IgnoreCase);
 static string[] Lesson(string raw,int slot){
  var g=GroupTag.Match(raw);
  string body=Regex.Replace(GroupTag.Replace(raw," ",1),@"\s+"," ").Trim();
  var m=Teacher.Match(body);
  string subject=m.Success?body.Substring(0,m.Index).Trim():body;
  string teacher=m.Success?m.Groups[1].Value+" "+m.Groups[2].Value+"."+m.Groups[3].Value+".":"";
  string room=m.Success?body.Substring(m.Index+m.Length).Trim():"";
  var prefix=Kind.Match(subject);
  string type="";
  if(prefix.Success){
   string code=prefix.Groups[1].Value.ToLowerInvariant();
   type=code=="л"?"Лекция":code=="пр"?"Практика":"Лабораторная";
   subject=subject.Substring(prefix.Length).Trim();
  }
  subject=subject.TrimEnd('-','–','—',' ');
  return new[]{slot.ToString(),g.Success?g.Groups[1].Value:"0",type,subject.Length>0?subject:"Занятие",teacher,room};
 }
 static int AddSlot(StringBuilder output,string raw,int slot){
  var rows=new List<string[]>();
  string item="";
  foreach(string part in raw.Split('\n')){
   string line=part.Trim();
   if(line=="")continue;
   if(Teacher.IsMatch(item)&&!Place.IsMatch(line)){
    rows.Add(Lesson(item,slot));item="";
   }
   item=(item+" "+line).Trim();
  }
  if(item!="")rows.Add(Lesson(item,slot));
  var marked=rows.FindAll(row=>row[2]!="");
  // Only the type can be shared, and only inside this table cell.
  if(marked.Count==1&&rows.Count>1&&rows.TrueForAll(row=>row[1]!="0")){
   foreach(var row in rows)if(row[2]=="")row[2]=marked[0][2];
  }
  foreach(var row in rows)output.AppendLine(string.Join("\t",row));
  return rows.Count;
 }
 static string Clean(string s){
  s=Regex.Replace(s,@"<!--[\s\S]*?--!?>","");
  s=Regex.Replace(s,@"<(BR\s*/?|/P)>","\n",RegexOptions.IgnoreCase);
  return Regex.Replace(WebUtility.HtmlDecode(Regex.Replace(s,"<[^>]+>","")),@"[ \t\r\u00a0]+"," ").Trim();
 }
 static string ConvertData(byte[] bytes){
  string html=Encoding.UTF8.GetString(bytes);
  if(html.Contains("ÈÈá-251"))bytes=Encoding.GetEncoding(28591).GetBytes(html);
  if(!html.Contains("ИИб-251"))html=Encoding.GetEncoding(1251).GetString(bytes);
  if(!html.Contains("ИИб-251"))throw new Exception();
  string[] wd={"Вск","Пнд","Втр","Срд","Чтв","Птн","Сбт"};
  var b=new StringBuilder(); int days=0,lessons=0;
  foreach(Match row in Regex.Matches(html,@"(?is)<tr\b.*?</tr>")){
   var cells=Regex.Matches(row.Value,@"(?is)<td\b.*?</td>");
   if(cells.Count<8)continue;
   var m=Regex.Match(Clean(cells[0].Value),@"^(\w{3}),\s*(\d+)\s+(\w+)");
   if(!m.Success)continue;
   int month=Array.IndexOf(ru.DateTimeFormat.MonthGenitiveNames,m.Groups[3].Value)+1;
   int day=int.Parse(m.Groups[2].Value),dow=Array.IndexOf(wd,m.Groups[1].Value);
   if(month<1||month>12||dow<0)continue;
   for(int y=DateTime.Today.Year-1;y<=DateTime.Today.Year+1;y++){
    if(day<1||day>DateTime.DaysInMonth(y,month))continue;
    var dt=new DateTime(y,month,day);
    if((int)dt.DayOfWeek!=dow)continue;
    b.AppendLine(dt.ToString("yyyy-MM-dd"));days++;
    for(int i=1;i<=7;i++){
     string s=Clean(cells[i].Value);if(s=="")continue;
     lessons+=AddSlot(b,s,i);
    }break;
   }
  }
  if(days<10||lessons==0)throw new Exception();
  return b.ToString();
 }
 static int SyncHome(){
  ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;
  foreach(string url in new[]{"https://kuzstu.ru/web-content/sitecontent/studentu/raspisanie/ИИб-251.html","https://raw.githubusercontent.com/nowicmisha2007-del/raspisanie-iib251/main/data/rasp.html"}){
   try{
    var req=(HttpWebRequest)WebRequest.Create(url);req.Timeout=10000;req.ReadWriteTimeout=10000;req.UserAgent="IIB251 Calendar";
    using(var resp=req.GetResponse())using(var stream=resp.GetResponseStream())using(var mem=new MemoryStream()){
     byte[] block=new byte[8192];int n;
     while((n=stream.Read(block,0,block.Length))>0){mem.Write(block,0,n);if(mem.Length>3000000)throw new Exception();}
     File.WriteAllText(cache+".new",ConvertData(mem.ToArray()));
     if(File.Exists(cache))File.Replace(cache+".new",cache,null);else File.Move(cache+".new",cache);return 0;
    }
   }catch{}
  }return 1;
 }
 const string Home="ИИб-251", Base="https://raw.githubusercontent.com/nowicmisha2007-del/raspisanie-iib251/main/data/";
 static string current=Path.Combine(folder,"active.txt");
 static JavaScriptSerializer json=new JavaScriptSerializer();
 class Group {public string name {get;set;}}
 class Table {
  public string name {get;set;}
  public object[][] lessons {get;set;}
  public Dictionary<string,int[]> dates {get;set;}
 }
 static bool Valid(string s){return Regex.IsMatch(s,@"^[А-Яа-яЁё]{1,14}-\d{3,5}$");}
 static string Get(string path){
  var req=(HttpWebRequest)WebRequest.Create(Base+path);
  req.Timeout=10000;req.ReadWriteTimeout=10000;
  using(var res=req.GetResponse())using(var stream=new StreamReader(res.GetResponseStream(),Encoding.UTF8))return stream.ReadToEnd();
 }
 static string ConvertJson(string raw,string name){
  var t=json.Deserialize<Table>(raw);
  if(t.name!=name||t.dates.Count<7||t.lessons.Length==0)throw new FormatException();
  var result=new StringBuilder();
  foreach(var day in t.dates.OrderBy(k=>k.Key)){
   if(!Regex.IsMatch(day.Key,@"^\d{4}-\d\d-\d\d$"))throw new FormatException();
   result.AppendLine(day.Key);
   foreach(int id in day.Value){
    var line=string.Join("\t",t.lessons[id]);
    if(!Regex.IsMatch(line,@"^[1-7]\t[0-3]\t([^\t\r\n]*\t){3}[^\t\r\n]*$"))throw new FormatException();
    result.AppendLine(line);
   }
  }
  return result.ToString();
 }
 static void Store(string path,string value){
  File.WriteAllText(path+".new",value,new UTF8Encoding(false));
  if(File.Exists(path))File.Replace(path+".new",path,null);else File.Move(path+".new",path);
 }
 static string Normalize(string s){return Regex.Replace(s,@"[-\s]","").ToLowerInvariant();}
 static string Pick(string active){
  Application.EnableVisualStyles();
  using(var dialog=new Form()){
   dialog.Text="Выбор группы · КузГТУ";dialog.StartPosition=FormStartPosition.CenterScreen;
   dialog.Font=new System.Drawing.Font("Segoe UI",11);
   dialog.ClientSize=new System.Drawing.Size(332,425);dialog.FormBorderStyle=FormBorderStyle.FixedDialog;
   dialog.MaximizeBox=false;dialog.MinimizeBox=false;
   var query=new TextBox{Left=16,Top=18,Width=300};
   var list=new ListBox{Left=16,Top=59,Width=300,Height=300,BorderStyle=BorderStyle.None};
   var ok=new Button{Text="Выбрать группу",Left=16,Top=367,Width=300,Height=42,DialogResult=DialogResult.OK};
   dialog.Controls.AddRange(new Control[]{query,list,ok});dialog.AcceptButton=ok;
   string catalog=Path.Combine(folder,"groups.json");
#if VERIFY
   catalog="";
   dialog.Opacity=0;dialog.ShowInTaskbar=false;
   dialog.Shown+=delegate{query.Text="ииб252";dialog.DialogResult=DialogResult.OK;};
#endif
   string raw;
   using(var reader=new StreamReader(typeof(Update).Assembly.GetManifestResourceStream("groups.json")))raw=reader.ReadToEnd();
   if(File.Exists(catalog))raw=File.ReadAllText(catalog);
   var names=json.Deserialize<Group[]>(raw).Select(g=>g.name).Where(Valid).OrderBy(n=>n).ToArray();
   Action filter=delegate{
    string before=list.SelectedItem as string??active;
    list.BeginUpdate();list.Items.Clear();
    string q=Normalize(query.Text);
    foreach(var n in names)if(Normalize(n).Contains(q))list.Items.Add(n);
    list.SelectedItem=before;
    if(list.SelectedIndex<0&&list.Items.Count>0)list.SelectedIndex=0;
    ok.Enabled=list.SelectedIndex>=0;list.EndUpdate();
   };
   filter();query.TextChanged+=delegate{filter();};
   list.DoubleClick+=delegate{if(ok.Enabled)ok.PerformClick();};
   return dialog.ShowDialog()==DialogResult.OK?list.SelectedItem as string:null;
  }
 }
 #if VERIFY
 [STAThread]
 static int Main(string[] args){
  Console.OutputEncoding=new UTF8Encoding(false);
  if(args[0]=="--theme")return Appearance(false,true);
  if(args[0]=="--test-picker"){
   if(Pick(Home)!="ИИб-252")return 2;
   ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;
   string sample=ConvertJson(Get("groups/"+Uri.EscapeDataString("ИСт-251")+".json"),"ИСт-251");
   if(!sample.Contains("Перловская М.А.\t0408")||!sample.Contains("Петрова С.С.\t5502а"))return 3;
   Console.WriteLine("Picker and online download OK");
  }else if(Directory.Exists(args[0])){
   foreach(string path in Directory.GetFiles(args[0],"*.json"))ConvertJson(File.ReadAllText(path),Path.GetFileNameWithoutExtension(path));
  }else Console.Write(ConvertData(File.ReadAllBytes(args[0])));
  return 0;
 }
#else
 [STAThread]
 static int Main(string[] args){
  bool pick=args.Length>0&&args[0]=="--pick";
  try{
   Directory.CreateDirectory(folder);
   if(args.Length>0&&args[0]=="--appearance")return Appearance(args.Length>1&&args[1]=="light",false);
   ServicePointManager.SecurityProtocol=SecurityProtocolType.Tls12;
   string name=File.Exists(current)?File.ReadAllText(current):Home;
   if(pick)name=Pick(name);
   if(name==null)return 2;
   if(!Valid(name))return 1;
   cache=Path.Combine(folder,name==Home?"days-v2.tsv":name+".tsv");
   bool fresh=false;
   try{
    if(name==Home&&SyncHome()==0)fresh=true;
    else{Store(cache,ConvertJson(Get("groups/"+Uri.EscapeDataString(name)+".json"),name));fresh=true;}
   }catch{if(!pick||!File.Exists(cache))throw;}
   if(pick)Store(current,name);
   if(!pick)try{
    var raw=Get("groups.json");
    if(json.Deserialize<Group[]>(raw).Length>200)Store(Path.Combine(folder,"groups.json"),raw);
   }catch{}
   return fresh?0:3;
  }catch{
   if(pick)MessageBox.Show("Не удалось загрузить расписание. Сохранена прежняя группа.","Расписание");
   return 1;
  }
 }
#endif
}
