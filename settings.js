(()=>{
const $=id=>document.getElementById(id),L=Look,C=()=>L.cfg,esc=s=>String(s).replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('"','&quot;');
const get=(k,d)=>{try{return JSON.parse(localStorage.getItem('look.'+k))??d}catch{return d}},save=(k,v)=>localStorage.setItem('look.'+k,JSON.stringify(v));
let user=get('themes',[]),fav=get('fav',[]),recent=get('recent',[]),timer,selected=get('last','');
function toast(s){clearTimeout(timer);$('toast').textContent=s;timer=setTimeout(()=>$('toast').textContent='',2500)}
function renamed(n){
 return typeof n==='string'?n.replace(/^(Windows · )?([^·]+?)(?= · (?:моя|копия)|$)/,(m,p,k)=>ThemeNames[k]?(p||'')+ThemeNames[k]:m):n
}
for(const t of user){t.config=L.clean(t.config);t.name=renamed(t.name)}
fav=fav.map(renamed);selected=renamed(selected);
const labels={mode:'Цветовой режим',contrast:'Высокая контрастность',theme:'Тема',acc:'Акцентный цвет',bg:'Фон',txt:'Цвет переднего плана',font:'Шрифт',card:'Карточки','card-hi':'Вторичный фон',mut:'Второстепенный текст',icons:'Значки',line:'Границы',navBg:'Навигация',selection:'Выделение текста',lec:'Лекции',pra:'Практики',lab:'Лабораторные',exam:'Экзамены',consult:'Консультации',g1:'1-я подгруппа',g2:'2-я подгруппа',g3:'3-я подгруппа',now:'Текущая пара',next:'Следующая пара',past:'Завершённые пары',today:'Сегодня',weekend:'Выходные',size:'Текст',weight:'Насыщенность',lineHeight:'Высота строки',heading:'Заголовки',time:'Время пары',zoom:'Масштаб',radius:'Скругление',opacity:'Непрозрачность карточек',blur:'Размытие',shadow:'Тени',gap:'Интервал между парами',icon:'Размер значков',density:'Плотность',style:'Карточки',nav:'Навигация',border:'Границы карточек',teacher:'Преподаватели',room:'Аудитории',summary:'Сводка дня',types:'Типы занятий',motion:'Стиль анимаций',speed:'Скорость',enter:'Появление карточек',tap:'Нажатия',fade:'Смена темы',menu:'Открытие меню',haptic:'Вибрация при нажатии',wSize:'Размер виджета',wOpacity:'Непрозрачность',wRadius:'Скругление углов',wFont:'Размер шрифта',wRows:'Количество пар',wCalendar:'Календарь',wTeacher:'Преподаватель',wRoom:'Аудитория',wLock:'Закрепить позицию',calendar:'Даты календаря',dots:'Отметки занятий'};
const help={mode:'Выберите светлую, тёмную или системную тему',theme:'Готовые палитры и ваши темы',contrast:'Сделать текст и границы заметнее',acc:'Выбранные элементы и кнопки',bg:'Основной фон приложения',txt:'Основной цвет текста',font:'Для меню, карточек и заголовков',haptic:'На поддерживаемых устройствах',wSize:'Для компактного режима отключите календарь',wFont:'В процентах от обычного размера'};
const units=k=>'zoom speed opacity shadow wSize wOpacity wFont lineHeight'.split(' ').includes(k)?'%':['weight','wRows'].includes(k)?'':' px';
function row(k){
 const v=C()[k],c=L.colors(C()),text=labels[k],attr=' aria-label="'+text+'" data-key="'+k+'"';
 let field='';
 if(k==='mode')field=['auto','light','dark'].map((m,i)=>'<button class="mode" data-mode="'+m+'" aria-pressed="'+(v===m)+'"><i class="miniature" style="--tile:'+['linear-gradient(90deg,#f9f9ff 50%,#111218 50%)','#fafafa','#101117'][i]+'"></i>'+['Система','Светлая','Тёмная'][i]+'</button>').join('');
 else if(k==='theme')field='<button id="themeList"><span class="dot" style="background:'+c.acc+'"></span>'+esc(selected||v)+'　⌄</button>';
 else if(L.colorKeys.includes(k))field='<button data-color="'+k+'"><span class="dot" style="background:'+c[k]+'"></span>'+c[k]+'</button>';
 else if(L.choices[k])field='<select'+attr+'>'+L.choices[k].map(a=>'<option value="'+a+'" '+(a===v?'selected':'')+'>'+({auto:'Система',on:'Вкл.',off:'Выкл.'}[a]||a)+'</option>').join('')+'</select>';
 else if(L.ranges[k]){const [min,max,step=1]=L.ranges[k];field='<input type="range" min="'+min+'" max="'+max+'" step="'+step+'" value="'+v+'"'+attr+'><output>'+v+units(k)+'</output>'}
 else field='<input type="checkbox" '+(v?'checked':'')+attr+'>';
 return '<div class="row"><div><b>'+text+'</b>'+(help[k]?'<small>'+help[k]+'</small>':'')+'</div><div class="value">'+field+'<button class="subtle" data-reset="'+k+'" title="Сбросить" aria-label="Сбросить '+text+'">↺</button></div></div>'
}
const blocks=[['Визуальный стиль','mode contrast theme acc bg txt font'],['Цвета интерфейса','card card-hi mut icons line navBg selection'],['Цвета расписания','lec pra lab exam consult g1 g2 g3 now next past today weekend'],['Шрифты и масштаб','size weight lineHeight heading time zoom'],['Интерфейс','style density nav radius opacity blur shadow gap icon border teacher room summary types'],['Анимации','motion speed enter tap fade menu haptic'],['Виджет Windows','wSize wOpacity wRadius wFont wRows wCalendar wTeacher wRoom wLock calendar today dots']];
function draw(){
 const opened=[...document.querySelectorAll('details[open]')].map(e=>e.id);
 $('controls').innerHTML=blocks.map(([title,keys],i)=>{
 const rows=keys.split(' ').map(row).join('');
 return i?'<details id="part'+i+'" '+(opened.includes('part'+i)?'open':'')+'><summary>'+title+'</summary>'+(i===6?'<p>Скачайте тему и откройте её в меню виджета «Внешний вид → Импорт». Цвета и шрифт берутся из текущей темы.</p>':'')+rows+(i===6?'<div class="actions"><button data-do="export">Скачать для Windows</button></div>':'')+'</details>':'<h2>'+title+'</h2>'+rows
 }).join('')+'<h2 id="transfer">Заметки и база</h2><p>Для переноса записей в приложение «Пары» на Android сохраните файл и выберите его в настройках приложения. Файл содержит личные записи и избранные группы.</p><div class="actions"><button data-do="library">Скачать заметки и базу</button></div><h2>Мои темы</h2><div class="actions">'+Object.entries({create:'Сохранить как…',duplicate:'Дублировать',rename:'Переименовать',remove:'Удалить',export:'Экспорт JSON',import:'Импорт JSON',share:'Поделиться',reset:'Сбросить оформление'}).map(([k,v])=>'<button data-do="'+k+'">'+v+'</button>').join('')+'</div><p>Настройки сохраняются на этом устройстве. После сброса ваши темы, заметки и выбор группы сохранятся.</p>';
 preview()
}
function preview(){
 const c=L.colors(C()),ratio=(a,b)=>(Math.max(L.lum(a),L.lum(b))+.05)/(Math.min(L.lum(a),L.lum(b))+.05);
 $('warning').textContent=Math.min(ratio(c.bg,c.txt),ratio(c.card,c.txt),ratio(c.card,c.mut))<4.5?'Низкий контраст текста. Попробуйте изменить фон или включить высокую контрастность.':'';
 let name=getGroup();
 let rows;
 try{const data=JSON.parse(localStorage.getItem('table3:'+name)).data; rows=data.lessons.filter(r=>r[3]&&r[4]).slice(0,2)}catch{}
 if(!rows?.length)rows=[[1,2,'Лабораторная','Физика','Молев Д.А.','1310'],[2,0,'Лекция','Физика','Елкин И.С.','1302']];
 $('demo').innerHTML='<div class="name">'+esc(name)+'<small>Пример</small></div>'+rows.map(([slot,g,t,s,p,r],i)=>'<div class="sample lesson '+(i?'next':'now')+'"><span class="cohort g'+Number(g)+'">'+(g?Number(g)+' п/г':'Вся группа')+'</span><span class="time">'+['','09:00','10:50','13:20','15:10','17:00','18:45','20:25'][slot]+'</span><div class="subj">'+esc(s)+'</div><small><span class="lecturer">'+esc(p)+' </span><span class="place">'+esc(r)+'</span></small><div class="lesson-kind"><span class="chip c-'+({Лекция:'lec',Практика:'pra',Лабораторная:'lab',Экзамен:'exam'}[t]||'cons')+'">'+esc(t)+'</span></div></div>').join('')
}
function getGroup(){try{return JSON.parse(localStorage.activeGroup)||'ИИб-251'}catch{return 'ИИб-251'}}
function select(name){selected=name;save('last',name)}
function copy(name){
 name=name?.trim().slice(0,36);if(!name)return;
 let n=name,i=2;while(Palettes[n]||user.some(t=>t.name===n))n=name+' '+i++;
 user.push({name:n,config:{...C()}});select(n);save('themes',user)
}
function change(k,v){
 if(L.colorKeys.includes(k)&&!selected)copy(C().theme+' · моя');
 const o={...C(),[k]:v};L.set(o);
 const item=user.find(t=>t.name===selected);
 if(item){item.config=C();save('themes',user)}
 preview()
}
function dialog(title,html){$('popTitle').textContent=title;$('panel').innerHTML=html;if(!$('pop').open)$('pop').showModal()}
function themes(){
 const list=[...user,...Object.keys(Palettes).map(name=>({name,config:L.clean({theme:name,mode:C().mode})}))];
 list.sort((a,b)=>Number(fav.includes(b.name))-Number(fav.includes(a.name)));
 dialog('Темы',list.map(({name,config},i)=>{
 const c=L.colors(config);return '<div class="value" style="max-width:none"><button class="themeItem" data-index="'+i+'"><i style="background:'+c.bg+';color:'+c.acc+'">Aa</i>'+esc(name)+'<span>'+[c.card,c.acc,c.txt].map(h=>'<b class="dot" style="background:'+h+'"></b>').join('')+'</span></button><button aria-label="Избранное" data-star="'+i+'">'+(fav.includes(name)?'★':'☆')+'</button></div>'
 }).join(''));
 $('panel').onclick=e=>{
 const b=e.target.closest('button');if(!b)return;
 const {name,config}=list[b.dataset.index??b.dataset.star];
 if(b.dataset.star!==undefined){fav=fav.includes(name)?fav.filter(n=>n!==name):[name,...fav];save('fav',fav);themes();return}
 if(user.some(t=>t.name===name)){select(name);L.set(config)}
 else{select('');const obj={...C(),theme:name,style:name==='Лазурь'?'Стекло':'Обычный'};for(const k of L.colorKeys)delete obj[k];L.set(obj)}
 $('pop').close();draw()
 }
}
function exportTheme(){return {version:1,name:selected||C().theme,config:C(),colors:L.colors(C())}}
async function action(a){
 if(a==='library'){
  try{
   const notes=JSON.parse(localStorage.getItem('notes_v1')||'[]');
   const base=JSON.parse(localStorage.getItem('base_v1')||'{"items":[],"cats":[]}');
   const stars=JSON.parse(localStorage.getItem('stars')||'[]');
   if(!stars.length&&!notes.length&&!base.items.length&&!base.cats.length)return toast('На этом устройстве пока нет записей');
   const file=new Blob([JSON.stringify({format:'pary-library-v1',notes,base,stars})],{type:'application/json'});
   const link=document.createElement('a');link.href=URL.createObjectURL(file);link.download='pary-library.json';link.click();setTimeout(()=>URL.revokeObjectURL(link.href),3000)
  }catch{toast('Не удалось сохранить записи')}
  return
 }
 const item=user.find(t=>t.name===selected);
 if(a==='reset'){if(!confirm('Сбросить оформление? Сохранённые темы останутся.'))return;select('');L.set(L.base)}
 if(a==='create')copy(prompt('Название темы',C().theme+' · моя'));
 if(a==='duplicate')copy((selected||C().theme)+' · копия');
 if(['rename','remove'].includes(a)){
 if(!item)return toast('Выберите свою тему или создайте копию');
 if(a==='remove'){if(!confirm('Удалить тему «'+selected+'»?'))return;user=user.filter(t=>t!==item);select('');L.set(L.base)}
 else{const name=prompt('Новое имя',selected)?.trim().slice(0,36);if(!name||Palettes[name]||user.some(t=>t.name===name))return;item.name=name;select(name)}
 save('themes',user)
 }
 if(a==='import')$('file').click();
 if(a==='share'||a==='export'){
 const file=new File([JSON.stringify(exportTheme(),null,2)],'schedule-theme.json',{type:'application/json'});
 if(a==='share'&&navigator.canShare?.({files:[file]})){try{await navigator.share({files:[file]})}catch{}return}
 const link=document.createElement('a');link.href=URL.createObjectURL(file);link.download=file.name;link.click();setTimeout(()=>URL.revokeObjectURL(link.href),3000);
 if(a==='share')toast('Передайте скачанный файл темы')
 }
 draw()
}
$('file').onchange=async e=>{
 try{const f=e.target.files[0];if(!f||f.size>50000)throw Error();
 const v=JSON.parse(await f.text());v.name=renamed(v.name);v.config.theme=ThemeNames[v.config.theme]||v.config.theme;if(v.version!==1||!v.config||typeof v.name!=='string'||!v.name.trim()||!L.choices.theme.includes(v.config.theme))throw Error();
 L.set(v.config);copy(v.name);draw();toast('Тема добавлена')
 }catch{toast('Не удалось прочитать файл темы')}e.target.value=''
};
$('controls').oninput=e=>{
 const el=e.target,k=el.dataset.key;if(!k)return;
 change(k,el.type==='checkbox'?el.checked:el.type==='range'?+el.value:el.value);
 if(el.type==='range')el.nextElementSibling.textContent=el.value+units(k);
 if(k==='contrast')draw()
};
$('controls').onclick=e=>{
 const b=e.target.closest('button');if(!b)return;
 const {mode,reset,color}=b.dataset;
 if(mode){change('mode',mode);draw()}
 if(reset){if(reset==='theme'){select('');const o={...C(),theme:'Сирень'};for(const k of L.colorKeys)delete o[k];L.set(o)}else change(reset,L.base[reset]);draw()}
 if(color)picker(color);
 if(b.id==='themeList')themes();
 if(b.dataset.do)action(b.dataset.do)
};
$('expand').onclick=e=>{e.target.textContent=document.querySelector('.preview').classList.toggle('full')?'Свернуть':'Развернуть'};
$('close').onclick=()=>$('pop').close();
$('pop').onclose=()=>{draw();$('panel').onclick=null;$('panel').oninput=null};
function picker(k){
 let hex=L.colors(C())[k],alpha=hex.length===9?parseInt(hex.slice(7),16):255;
 const swatches=[...new Set([...recent,'#b9abff','#70e1d4','#ff99bb','#ffbb77','#3762c1','#ffffff','#191919','#000000'])];
 dialog(labels[k],'<input type="color" id="wheel" aria-label="Цвет"><div class="row"><input type="text" id="hex" maxlength="9" aria-label="HEX"><button id="copy">Копировать</button></div>'+['RGB','HSL'].map(group=>'<div class="row">'+group+[...group].map((x,i)=>'<input type="number" aria-label="'+x+'" min="0" max="'+(group==='RGB'?255:i===0?360:100)+'" id="ch'+x+'">').join('')+'</div>').join('')+'<div class="row">Непрозрачность<input id="alpha" type="range" min="0" max="255" value="'+alpha+'"></div><div class="swatches">'+swatches.map(x=>'<button data-hex="'+x+'" aria-label="'+x+'" style="background:'+x+'"></button>').join('')+'</div><button id="done">Готово</button>');
 const byte=n=>Math.round(n).toString(16).padStart(2,'0');
 function sync(skip){
 const rgb=[1,3,5].map(i=>parseInt(hex.slice(i,i+2),16)),[r,g,b]=rgb.map(n=>n/255),v=Math.max(r,g,b),d=v-Math.min(r,g,b),l=v-d/2;
 const h=d?((v===r?(g-b)/d:v===g?(b-r)/d+2:(r-g)/d+4)*60+360)%360:0;
 const vals=rgb.concat([h,d?100*d/(1-Math.abs(2*l-1)):0,l*100]);
 [...'RGBHSL'].forEach((x,i)=>{if(!skip.includes(x))$('ch'+x).value=Math.round(vals[i])});
 $('wheel').value=hex.slice(0,7);$('alpha').value=alpha;if(skip!=='hex')$('hex').value=hex
 }
 sync('');
 function set(x,skip=''){
 hex=x.slice(0,7)+(alpha<255?byte(alpha):'');sync(skip);change(k,hex)
 }
 $('panel').oninput=e=>{
 const id=e.target.id,x=e.target.value;
 if(id==='wheel')set(x);
 if(id==='alpha'){alpha=+x;set(hex)}
 if(id==='hex'&&/^#?[0-9a-f]{6}([0-9a-f]{2})?$/i.test(x)){let v='#'+x.replace('#','');alpha=v.length===9?parseInt(v.slice(7),16):255;set(v,'hex')}
 if(!id.startsWith('ch')||!e.target.validity.valid||!x)return;
 const values=g=>[...g].map(y=>+$('ch'+y).value);
 if('RGB'.includes(id[2]))set('#'+values('RGB').map(byte).join(''),'RGB');
 else{
 const [h,s,light]=values('HSL'),l=light/100,a=s/100*Math.min(l,1-l);
 set('#'+[0,8,4].map(n=>{const t=(n+h/30)%12;return byte(255*(l-a*Math.max(-1,Math.min(t-3,9-t,1))))}).join(''),'HSL')
 }
 };
 $('panel').onclick=async e=>{
 const x=e.target.dataset.hex;if(x){alpha=x.length===9?parseInt(x.slice(7),16):255;set(x)}
 if(e.target.id==='copy'){try{await navigator.clipboard.writeText(hex);e.target.textContent='Готово'}catch{$('hex').select()}}
 if(e.target.id==='done'){recent=[hex,...recent.filter(v=>v!==hex)].slice(0,6);save('recent',recent);$('pop').close()}
 }
}
draw()
})();
