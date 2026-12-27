(()=>{
const key='look.v1',root=document.documentElement,P=window.Palettes;
const fonts=['Системный','Inter','Roboto','Manrope','Montserrat','Open Sans','Nunito','Ubuntu','Onest','JetBrains Mono','IBM Plex Sans'];
const base={theme:'Сирень',mode:'dark',contrast:'auto',font:fonts[0],size:16,weight:500,lineHeight:145,heading:23,time:17,zoom:100,radius:20,opacity:100,blur:0,shadow:6,gap:14,icon:21,density:'Стандартная',style:'Обычный',nav:'Плавающая',border:true,teacher:true,room:true,summary:true,types:true,motion:'Стандартные',speed:100,enter:true,tap:true,fade:true,menu:true,haptic:false,
wSize:100,wOpacity:100,wRadius:24,wFont:100,wRows:3,wCalendar:true,wTeacher:true,wRoom:true,wLock:false};
const light=matchMedia('(prefers-color-scheme: light)'),contrast=matchMedia('(prefers-contrast: more)');
const colorKeys='acc bg card card-hi txt mut icons line navBg selection lec pra lab exam consult g1 g2 g3 now next past today weekend calendar dots'.split(' ');
const choices={font:fonts,theme:Object.keys(P),mode:['auto','light','dark'],contrast:['auto','on','off'],density:['Компактная','Стандартная','Свободная'],style:['Обычный','Минимализм','Стекло'],nav:['Плавающая','Классическая'],motion:['Отключены','Минимальные','Стандартные','Плавные','Выразительные']};
const ranges={size:[12,22],weight:[300,800,50],lineHeight:[110,200,5],heading:[16,32],time:[12,24],zoom:[80,130,5],radius:[0,32],opacity:[0,100],blur:[0,30],shadow:[0,100],gap:[0,32],icon:[16,28],speed:[50,200,10],wSize:[75,150,5],wOpacity:[30,100],wRadius:[0,32],wFont:[85,115,5],wRows:[1,3]};
function read(){try{return JSON.parse(localStorage.getItem(key))||{mode:localStorage.rasp_theme||'dark'}}catch{return {}}}
function clean(o){
 o={...o,theme:ThemeNames[o.theme]||o.theme};
 const v={...base};
 for(const k in base){
  if(choices[k]?.includes(o[k])||typeof base[k]==='boolean'&&typeof o[k]==='boolean')v[k]=o[k];
  if(ranges[k]&&Number.isFinite(o[k]))v[k]=Math.max(ranges[k][0],Math.min(ranges[k][1],Math.round(o[k])))
 }
 for(const k of colorKeys)if(/^#[a-f0-9]{6}([a-f0-9]{2})?$/i.test(o[k]))v[k]=o[k];
 return v
}
let cfg=clean(read());
const lum=h=>[1,3,5].map(i=>parseInt(h.slice(i,i+2),16)/255).reduce((a,c,i)=>a+[.2126,.7152,.0722][i]*(c<=.04045?c/12.92:((c+.055)/1.055)**2.4),0);
function colors(o){
 const l=o.mode==='light'||o.mode==='auto'&&light.matches;
 let [bg,card,txt,acc,la]=P[o.theme].split(' ').map(x=>'#'+x);
 if(l){bg='#f4f4fa';card='#ffffff';txt='#19192b';acc=la}
 acc=o.acc||acc;card=o.card||card;txt=o.txt||txt;
 const c={bg,card,txt,acc,mut:l?'#60637b':'#afb2c6','card-hi':l?'#ececf6':'#333443',line:l?'#27234d18':'#ffffff18',icons:txt,navBg:card,selection:acc,lec:acc,pra:l?'#9e4309':'#ffc08b',lab:l?'#007354':'#66e0b0',exam:l?'#ac264a':'#ff91ac',consult:acc,g1:acc,g2:l?'#006e63':'#70e1d4',g3:l?'#aa3876':'#ffafd3',now:acc,next:acc,past:l?'#63667b':'#aaaec1',today:acc,weekend:l?'#93355a':'#f6a9c1',calendar:txt,dots:acc};
 for(const k of colorKeys)if(o[k])c[k]=o[k];
 if(o.contrast==='on'||o.contrast==='auto'&&contrast.matches){
 const dark=lum(c.bg)<.18; c.bg=dark?'#000000':'#ffffff';c.card=c.bg;c.mut=c.txt=c.icons=c.line=dark?'#ffffff':'#000000';c.acc=dark?'#ffff66':'#002b83';c.navBg=c.bg;c['card-hi']=c.bg
 }
 c.ink=lum(c.acc)>.18?'#13131b':'#ffffff';return c
}
let fontLink;
function apply(){
 const c=colors(cfg),b=document.body,style=b.style;
 b.classList.toggle('light',cfg.mode==='light'||cfg.mode==='auto'&&light.matches);
 root.style.colorScheme=b.classList.contains('light')?'light':'dark';
 for(const k in c)style.setProperty('--'+k,c[k]);
 document.querySelector('meta[name=theme-color]').content=c.bg;
 for(const k of ['size','heading','time','radius','gap','icon','blur'])style.setProperty('--'+k,cfg[k]+'px');
 const glass=cfg.style==='Стекло',minimal=cfg.style==='Минимализм';
 const vars={weight:cfg.weight,leading:cfg.lineHeight/100,zoom:cfg.zoom/100,alpha:(minimal?0:glass?cfg.opacity*.72:cfg.opacity)+'%',shade:(minimal?0:cfg.shadow/200),pad:({'Компактная':10,'Стандартная':17,'Свободная':24}[cfg.density])+'px',frost:(glass?Math.max(14,cfg.blur):cfg.blur)+'px',duration:({Отключены:0,Минимальные:85,Стандартные:200,Плавные:320,Выразительные:420}[cfg.motion]*100/cfg.speed)+'ms',face:cfg.font===fonts[0]?'system-ui':'"'+cfg.font+'",system-ui'};
 for(const k in vars)style.setProperty('--'+k,vars[k]);
 for(const k of ['teacher','room','summary','types','enter','tap','fade','menu','border'])b.classList.toggle('no-'+k,!cfg[k]);
 b.classList.toggle('big',cfg.heading>24||cfg.zoom>105);b.classList.toggle('classic',cfg.nav==='Классическая');b.classList.toggle('still',cfg.motion==='Отключены');b.classList.toggle('express',cfg.motion==='Выразительные');
 b.classList.toggle('custom',cfg.theme!=='Сирень'||!!cfg.acc||!!cfg.bg);
 if(cfg.font!==fonts[0]&&fontLink?.dataset.face!==cfg.font){
 fontLink?.remove();fontLink=document.createElement('link');fontLink.rel='stylesheet';fontLink.dataset.face=cfg.font; fontLink.href='https://fonts.googleapis.com/css2?family='+encodeURIComponent(cfg.font)+'&display=swap';document.head.append(fontLink)
 }
}
function set(o){cfg=clean(o);apply();try{localStorage.setItem(key,JSON.stringify(cfg))}catch{}}
window.Look={get cfg(){return cfg},colors,clean,base,fonts,choices,ranges,colorKeys,lum,set};
apply();
for(const q of [light,contrast])q.addEventListener('change',apply);
addEventListener('pageshow',()=>{cfg=clean(read());apply()});
addEventListener('storage',e=>{if(e.key===key){cfg=clean(read());apply()}});
document.addEventListener('click',e=>{if(cfg.haptic&&e.target.closest('button,a,summary'))navigator.vibrate?.(9)});
document.addEventListener('DOMContentLoaded',()=>{
 const btn=document.getElementById('btnTheme');
 if(btn)btn.onclick=()=>set({...cfg,mode:document.body.classList.contains('light')?'dark':'light'});
});
})();
