using System;
using System.IO;
using System.Collections.Generic;
using System.Globalization;
using System.Net;
using System.Text;
using System.Text.RegularExpressions;

class Update {
 static readonly CultureInfo ru=CultureInfo.GetCultureInfo("ru-RU");
 static string folder=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"IIB251Widget");
 static string cache=Path.Combine(folder,"days-v2.tsv");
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
 static int Sync(){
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
 #if VERIFY
 static int Main(string[] args){
  Console.OutputEncoding=new UTF8Encoding(false);
  Console.Write(ConvertData(File.ReadAllBytes(args[0])));
  return 0;
 }
#else
 static int Main(){try{Directory.CreateDirectory(folder);return Sync();}catch{return 1;}}
#endif
}
