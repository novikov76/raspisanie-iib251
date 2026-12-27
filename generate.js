const fs=require('node:fs');
const read=f=>fs.readFileSync(f,'utf8');
const save=(file,data)=>fs.writeFileSync(file,JSON.stringify(data)+'\n');
function monday(d){
 const m=new Date(d);m.setHours(12,0,0,0);m.setDate(m.getDate()-(m.getDay()+6)%7);return m
}
function schoolYear(d){
 const y=d.getFullYear();
 return d>=monday(new Date(y,8,1))?y:y-1
}
const MONR={'января':1,'февраля':2,'марта':3,'апреля':4,'мая':5,'июня':6,'июля':7,'августа':8,'сентября':9,'октября':10,'ноября':11,'декабря':12};
// Read each slot independently. An instructor line ends the current lesson.
// Never carry a subgroup, room or instructor into the next entry.
function cellText(td){
 return td.replace(/<!--[\s\S]*?--!?>/g,'')
  .replace(/<br\s*\/?>|<\/p\s*>/gi,'\n').replace(/<[^>]+>/g,'')
  .replace(/&nbsp;|&#160;|&#xa0;|\u00a0/gi,' ').replace(/&amp;/gi,'&')
  .replace(/[ \t\r]+/g,' ').trim()
}
const instructor=/(?:^|\s)([А-ЯЁ][а-яё]+(?:-[А-ЯЁ][а-яё]+)?)\s+([А-ЯЁ])\s*\.?\s*([А-ЯЁ])\.?(?=\s|$)/;
const subgroup=/(?:^|\s|[-–—])\s*([1-9])\s*(?:п\s*\/\s*г|подгруппа)(?=[\s,.:;–—-]|$)\.?/i;
const kind=/^([Лл][Аа][Бб](?:ораторная)?|[Пп][Рр]|[Лл])(?:\.\s*|\s+|(?=[А-ЯЁ]))/;
function parseSlot(raw,slot){
 const result=[];
 let parts=[];
 function finish(){
  let body=parts.join(' ').replace(/\s+/g,' ').trim();
  parts=[];
  if(!body)return;
  const g=body.match(subgroup);
  const group=g?Number(g[1]):0;
  if(g)body=body.replace(subgroup,' ').replace(/\s+/g,' ').trim();
  const who=body.match(instructor);
  let subject=who?body.slice(0,who.index).trim():body;
  const teacher=who?who[1]+' '+who[2]+'.'+who[3]+'.':'';
  const room=who?body.slice(who.index+who[0].length).trim():'';
  const extra=subject.match(/^(лек\.|уч\.пр\.|экз\.|конс\.|КП|КР)\s*/);
  const token=subject.match(kind);
  let type='';
  if(extra){
   type={'лек.':'Лекция','уч.пр.':'Учебная практика','экз.':'Экзамен','конс.':'Консультация','КП':'Курсовой проект','КР':'Курсовая работа'}[extra[1]];
   subject=subject.slice(extra[0].length).trim()
  }else if(token){
   const code=token[1].toLowerCase();
   type=code==='л'?'Лекция':code==='пр'?'Практика':'Лабораторная';
   subject=subject.slice(token[0].length).trim()
  }
  subject=subject.replace(/[-–—]\s*$/,'').trim();
  result.push({slot,type,subject:subject||'Занятие',group,teacher,room})
 }
 for(const line of raw.split('\n').map(s=>s.trim()).filter(Boolean)){
  if(parts.length&&instructor.test(parts.join(' '))&&!/^(?:ауд\.?\s*)?(?:\d+[а-яёa-z]?(?:\s+лекционная)?|лыж\/б)$/i.test(line))finish();
  parts.push(line)
 }
 finish();
 // A single abbreviation at the start of a cell covers both subgroups.
 const marked=result.filter(l=>l.type);
 if(marked.length===1&&result.length>1&&result.every(l=>l.group)){
  for(const entry of result)if(!entry.type)entry.type=marked[0].type
 }
 if(result.length>1&&result.every(l=>l.group)){
  const named=result.filter(l=>l.subject!=='Занятие');
  if(named.length===1)for(const l of result)l.subject=named[0].subject
 }
 return result
}
function parseHtml(html){const days={};
 const tbls=html.match(/<TABLE[\s\S]*?<\/TABLE>/gi)||[];
 for(const tbl of tbls){const rows=tbl.match(/<TR[\s\S]*?<\/TR>/gi)||[];
  for(const row of rows){const cells=row.match(/<TD[\s\S]*?<\/TD>/gi)||[];if(cells.length<8)continue;
   const m=cellText(cells[0]).match(/^([А-ЯЁ][а-яё]{2}),\s*(\d{1,2})\s+([а-яё]+)/);if(!m)continue;
   const mon=MONR[m[3]];if(!mon)continue;const dow=['Вск','Пнд','Втр','Срд','Чтв','Птн','Сбт'].indexOf(m[1]);
   const base=schoolYear(new Date())+(mon<8||(mon===8&&+m[2]<25)?1:0);
   const year=[base,base-1,base+1].find(y=>new Date(y,mon-1,+m[2]).getDay()===dow);
   if(!year)continue;
   const key=year+'-'+String(mon).padStart(2,'0')+'-'+m[2].padStart(2,'0');const ls=[];
   for(let s=1;s<=7;s++){let raw=cells[s]?cellText(cells[s]):'';if(!raw)continue;
    ls.push(...parseSlot(raw,s))
   }
   days[key]=ls}}
 return days}

const catalog=JSON.parse(read('.tables/list.json'));
const published=[];
fs.mkdirSync('data/groups',{recursive:true});
for(const g of catalog){
 const src='.tables/'+g.name+'.html', dst='data/groups/'+g.name+'.json';
 if(fs.existsSync(src)){
  const raw=fs.readFileSync(src);
  const html=new TextDecoder('windows-1251').decode(raw);
  const days=parseHtml(html);
  if(Object.keys(days).length>=7&&html.includes(g.name)){
   const lessons=[], dates={};
   for(const [date,rows] of Object.entries(days)){
    dates[date]=rows.map(({slot,group,type,subject,teacher,room})=>{
     const lesson=JSON.stringify([slot,group,type,subject,teacher,room]);
     const id=lessons.indexOf(lesson);
     return id<0?lessons.push(lesson)-1:id
    })
   }
   if(lessons.length){
    save(dst,{name:g.name,lessons:lessons.map(s=>JSON.parse(s)),dates});
    if(g.name==='ИИб-251')fs.writeFileSync('data/rasp.html',raw)
   }else delete g.stamp
  }else delete g.stamp
 }
 if(fs.existsSync(dst))published.push(g);
 else console.warn('Missing',g.name)
}
if(published.length<catalog.length*.90)throw Error('Incomplete collection');
save('data/groups.json',published);
console.log('Available',published.length);
