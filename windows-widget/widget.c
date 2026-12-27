#define UNICODE
#define _UNICODE
#include <windows.h>
#include <windowsx.h>
#include <shellapi.h>
#include <commctrl.h>
#include <stdio.h>
#include <wchar.h>
#include <time.h>
#include "seed.h"
#define TRAY (WM_APP+10)
#define SHOWME (WM_APP+11)
#define SITE L"https://nowicmisha2007-del.github.io/raspisanie-iib251/"
static HWND win,tip,host;
static int hidden, quitting, leftPos, topPos;
static void attach(void);
static void redraw(void);
static NOTIFYICONDATA ni;
static UINT restart;
static wchar_t dir[1024],cache[1100],prefs[1100],app[1100],*data,lines[32][720];
static int slots[32],count,known,off,dark,sel,today,grid[42],dpi=96,failed,hover=-1;
static time_t checked;
static HANDLE job;
static const wchar_t *months[]={L"",L"Январь",L"Февраль",L"Март",L"Апрель",L"Май",L"Июнь",L"Июль",L"Август",L"Сентябрь",L"Октябрь",L"Ноябрь",L"Декабрь"};
static const wchar_t *gen[]={L"",L"января",L"февраля",L"марта",L"апреля",L"мая",L"июня",L"июля",L"августа",L"сентября",L"октября",L"ноября",L"декабря"};
static const wchar_t *week[]={L"Пн",L"Вт",L"Ср",L"Чт",L"Пт",L"Сб",L"Вс"};
static const wchar_t *times[]={L"",L"09:00",L"10:50",L"13:20",L"15:10",L"17:00",L"18:45",L"20:25"};
static int zoom=100,radiusSetting=24,rows=3,opacity=100,textScale=100,calendar=1,locked,teachers=1,rooms=1;
static int palette[11]={-1,-1,-1,-1,-1,-1,-1,-1,-1,-1,-1};
static wchar_t face[32]=L"Segoe UI";
static int appearanceOpen;
static int px(int n){return MulDiv(n,9*dpi*zoom,96000);}
static int cardWidth(){return px(calendar?520:278);}
static int cardHeight(){return px(calendar?248:248-(3-rows)*56);}
static int tone(int index,int fallback){return palette[index]<0?fallback:palette[index];}
static void style(){
 wchar_t path[1100];swprintf(path,1100,L"%ls\\appearance.ini",dir);
 const wchar_t* names[]={L"bg",L"txt",L"mut",L"acc",L"card-hi",L"calendar",L"today",L"dots",L"g1",L"g2",L"g3"};
 for(int i=0;i<11;i++)palette[i]=(int)GetPrivateProfileIntW(L"style",names[i],-1,path);
 #define OPT(k,d,lo,hi) min(hi,max(lo,(int)GetPrivateProfileIntW(L"style",L##k,d,path)))
 zoom=OPT("wSize",100,75,150);textScale=OPT("wFont",100,85,115);rows=OPT("wRows",3,1,3);
 radiusSetting=OPT("wRadius",24,0,32);opacity=OPT("wOpacity",100,30,100);
 calendar=OPT("wCalendar",1,0,1);locked=OPT("wLock",0,0,1);
 teachers=OPT("wTeacher",1,0,1);rooms=OPT("wRoom",1,0,1);
 GetPrivateProfileStringW(L"style",L"font",L"Segoe UI",face,32,path);
 #undef OPT
}
static int now(){SYSTEMTIME s;GetLocalTime(&s);return s.wYear*10000+s.wMonth*100+s.wDay;}
static int date(int y,int m,int d,int *wd){
 struct tm t={0};t.tm_year=y-1900;t.tm_mon=m-1;t.tm_mday=d;t.tm_hour=12;t.tm_isdst=-1;
 mktime(&t);if(wd)*wd=(t.tm_wday+6)%7;
 return (t.tm_year+1900)*10000+(t.tm_mon+1)*100+t.tm_mday;
}
static wchar_t *find(int k){
 wchar_t key[20];swprintf(key,20,L"%04d-%02d-%02d",k/10000,k/100%100,k%100);
 wchar_t *p=wcsstr(data,key);if(!p)return NULL;p+=10;while(*p==13||*p==10)p++;return p;
}
static int groupFilter,limit=2;
static wchar_t active[32]=L"ИИб-251",subPath[1100];
static void activeGroup(){
 wchar_t path[1100],name[32]={0};
 swprintf(path,1100,L"%ls\\active.txt",dir);
 FILE *f=_wfopen(path,L"rb");
 if(f){
  char buf[64]={0};fread(buf,1,63,f);fclose(f);
  if(MultiByteToWideChar(CP_UTF8,MB_ERR_INVALID_CHARS,buf,-1,name,32)>1){
   int ok=1;
   for(wchar_t *c=name;*c;c++)if(!((*c>=L'А'&&*c<=L'я')||*c==L'ё'||*c==L'Ё'||*c==L'-'||(*c>=48&&*c<=57)))ok=0;
   swprintf(path,1100,L"%ls\\%ls.tsv",dir,name);
   if(ok&&GetFileAttributes(path)!=INVALID_FILE_ATTRIBUTES)wcscpy(active,name);
  }
 }
 if(!wcscmp(active,L"ИИб-251"))swprintf(cache,1100,L"%ls\\days-v2.tsv",dir);
 else swprintf(cache,1100,L"%ls\\%ls.tsv",dir,active);
 swprintf(subPath,1100,L"%ls\\%ls.sub",dir,active);
}
static void restoreFilter(int fallback){
 groupFilter=fallback;
 FILE *f=_wfopen(subPath,L"r");
 if(f){int n;if(fscanf(f,"%d",&n)==1&&n>=0&&n<=limit)groupFilter=n;fclose(f);}
}
static const wchar_t *filterLabels[]={L"Обе",L"1-я",L"2-я",L"3-я"};
static const wchar_t *groups[]={L"Вся группа",L"1-я подгруппа",L"2-я подгруппа",L"3-я подгруппа"};
typedef struct {
 int group;
 wchar_t fields[600];
 wchar_t *type,*subject,*teacher,*room;
} Lesson;
static Lesson lessons[32];
static int isEntry(const wchar_t *p){
 return p&&p[0]>=L'1'&&p[0]<=L'7'&&p[1]==L'\t'&&
        p[2]>=L'0'&&p[2]<=L'3'&&p[3]==L'\t';
}
static int matches(const wchar_t *p){
 return !groupFilter||p[2]==L'0'||p[2]==L'0'+groupFilter;
}
static wchar_t *nextEntry(wchar_t *p){
 p+=wcscspn(p,L"\r\n");return p+wcsspn(p,L"\r\n");
}
static int hasLessons(int key){
 for(wchar_t *p=find(key);isEntry(p);p=nextEntry(p))if(matches(p))return 1;
 return 0;
}
static void addLesson(const wchar_t *p){
 Lesson *l=&lessons[count];
 size_t len=wcscspn(p+4,L"\r\n");
 if(!len||len>=600)return;
 wmemcpy(l->fields,p+4,len);l->fields[len]=0;
 l->type=l->fields;
 wchar_t *q=wcschr(l->type,L'\t');if(!q)return;*q=0;l->subject=q+1;
 q=wcschr(l->subject,L'\t');if(!q)return;*q=0;l->teacher=q+1;
 q=wcschr(l->teacher,L'\t');if(!q)return;*q=0;l->room=q+1;
 slots[count]=p[0]-L'0';l->group=p[2]-L'0';
 swprintf(lines[count],720,L"%ls · %ls · %ls\n%ls\n%ls%ls%ls",times[slots[count]],
  groups[l->group],*l->type?l->type:L"Занятие",l->subject,l->teacher,
  *l->room&&*l->teacher?L" · ":L"",l->room);
 count++;
}
static const wchar_t *shortTitle(const wchar_t *s){
 static const wchar_t *titles[][2]={
  {L"Информационные технологии в профессиональной деятельности",L"ИТ в проф. деятельности"},
  {L"Информационные технологии и программирование",L"ИТ и программирование"},
  {L"Математическая логика и теория алгоритмов",L"Мат. логика и алгоритмы"},
  {L"Теория информационных процессов и систем",L"Теория инф. процессов"},
  {L"Дополнительные главы математики",L"Доп. главы математики"},
  {L"Дисциплины по физической культуре и спорту - базовые виды спорта",L"Физкультура"}
 };
 for(size_t i=0;i<sizeof(titles)/sizeof(titles[0]);i++)if(!wcscmp(s,titles[i][0]))return titles[i][1];
 return s;
}
static const wchar_t *shortKind(const wchar_t *t){
 if(!wcscmp(t,L"Лабораторная"))return L"лаб.";
 if(!wcscmp(t,L"Практика"))return L"пр.";
 if(!wcscmp(t,L"Лекция"))return L"лек.";
 return L"";
}
static void pick(int k){
 if(k<19710101||k>29991231)return;
 if(tip)SendMessage(tip,TTM_POP,0,0);
 sel=k;off=count=0;hover=-2;
 int y=k/10000,m=k/100%100,w;date(y,m,1,&w);
 for(int i=0;i<42;i++)grid[i]=date(y,m,i+1-w,NULL);
 wchar_t *p=find(k);known=p!=NULL;
 while(isEntry(p)&&count<32){if(matches(p))addLesson(p);p=nextEntry(p);}
 if(win)redraw();
}
static void load(){
 FILE *f=_wfopen(cache,L"rb");unsigned char *b=NULL;
 if(f){fseek(f,0,SEEK_END);long n=ftell(f);rewind(f);
 if(n>100&&n<3000000){b=calloc(n+1,1);if(fread(b,1,n,f)!=(size_t)n){free(b);b=NULL;}}fclose(f);}
 const char *src=(const char*)(b?b:seed);
 int n=MultiByteToWideChar(CP_UTF8,0,src,-1,NULL,0);free(data);data=calloc(n+1,sizeof(wchar_t));
 MultiByteToWideChar(CP_UTF8,0,src,-1,data,n);free(b);
 limit=wcsstr(data,L"\t3\t")?3:2;
 if(groupFilter>limit)groupFilter=0;
 pick(sel);
}
static void save(){RECT r;if(!GetWindowRect(win,&r))return;leftPos=r.left;topPos=r.top;FILE *f=_wfopen(prefs,L"w");if(f){fprintf(f,"%ld\n%ld\n%s\n%d\n",r.right-MulDiv(520,dpi,96),r.top,dark?"True":"False",groupFilter);fclose(f);}}
// Temporary surfaces for one redraw. Only a single line of text is supersampled.
// RGB is stored as premultiplied BGRA, matching the desktop compositor.
static DWORD *pixels;
static BYTE *maskBits;
static int width,height,scale,maskStride,maskRows;
static HFONT fonts[2][28];
static inline DWORD over(DWORD under,DWORD ink,int a){
 if(a>=255)return 0xff000000|ink;
 if(!a)return under;
 unsigned b=255-a;
 return 0xff000000u|((((ink>>16&255)*a+(under>>16&255)*b+127)/255)<<16)|
  ((((ink>>8&255)*a+(under>>8&255)*b+127)/255)<<8)|
  (((ink&255)*a+(under&255)*b+127)/255);
}
// Evaluate just the curved boundary at 8x8, not the entire bitmap.
static int coverage(int x,int y,int w,int h,int diameter){
 int dx=diameter-2*min(x,w-1-x)-1,dy=diameter-2*min(y,h-1-y)-1;
 if(dx<=0||dy<=0)return 255;
 int v=dx*dx+dy*dy-diameter*diameter;
 if(v < -3*diameter)return 255;
 if(v > 3*diameter+2)return 0;
 int n=0;
 for(int u=-7;u<=7;u+=2)for(int t=-7;t<=7;t+=2){
  int ex=dx*8+u,ey=dy*8+t;
  n+=(ex*ex+ey*ey<=diameter*diameter*64);
 }
 return (n*255+32)/64;
}
static void box(HDC dc,int x,int y,int w,int h,int r,int c){
 int l=px(x),t=px(y),rw=min(width,px(x+w))-l,rh=min(height,px(y+h))-t;
 int diam=min(px(r),min(rw,rh));
 for(int j=0;j<rh;j++){
  DWORD *row=pixels+(j+t)*width+l;
  for(int i=0;i<rw;i++){
   int a=diam?coverage(i,j,rw,rh,diam):255;
   row[i]=over(row[i],c,a);
  }
 }
}
static void corners(void){
 int radius=px(radiusSetting);
 for(int j=0;j<radius;j++)for(int i=0;i<radius;i++){
  int a=coverage(i,j,width,height,radius*2);
  if(a==255)continue;
  for(int k=0;k<4;k++){
   DWORD *p=pixels+((k&1)?width-i-1:i)+((k&2)?height-j-1:j)*width;
   DWORD c=*p;
   *p=((DWORD)a<<24)|((((c>>16&255)*a+127)/255)<<16)|
     ((((c>>8&255)*a+127)/255)<<8)|(((c&255)*a+127)/255);
  }
 }
}
static void label(HDC dc,const wchar_t*s,int x,int y,int w,int h,int size,int color,int style){
 int l=px(x),t=px(y),rw=px(x+w)-l,rh=px(y+h)-t;
 if(!dc||!maskBits||rw*scale>maskStride||rh*scale>maskRows||l<0||t<0||l+rw>width||t+rh>height)return;
 HFONT *fp=&fonts[style&1][size];
 if(!*fp)*fp=CreateFont(-MulDiv(px(size*scale),textScale,100),0,0,0,(style&1)?650:400,0,0,0,DEFAULT_CHARSET,
     OUT_TT_PRECIS,0,NONANTIALIASED_QUALITY,0,face);
 HGDIOBJ old=SelectObject(dc,*fp);
 RECT r={0,0,rw*scale,rh*scale};
 PatBlt(dc,0,0,r.right,r.bottom,BLACKNESS);
 UINT flags=DT_NOPREFIX|DT_END_ELLIPSIS|((style&2)?DT_CENTER:0);
 if(style&4){RECT a=r;DrawText(dc,s,-1,&a,DT_WORDBREAK|DT_CALCRECT|DT_NOPREFIX);
  if(a.bottom<r.bottom)r.top+=(r.bottom-a.bottom)/2;
  flags|=DT_WORDBREAK|DT_EDITCONTROL;
 }else flags|=DT_SINGLELINE|DT_VCENTER;
 DrawText(dc,s,-1,&r,flags);SelectObject(dc,old);GdiFlush();
 int n=scale*scale;
 for(int j=0;j<rh;j++){
  DWORD *dst=pixels+(j+t)*width+l;
  for(int i=0;i<rw;i++){
   BYTE *src=maskBits+(j*maskStride+i)*scale;int a=0;
   for(int u=0;u<scale;u++,src+=maskStride)for(int v=0;v<scale;v++)a+=src[v];
   if(a){
    a=(a+n/2)/n;
    // Keep fine strokes legible on a light background.
    if(!dark)a+=a*(255-a)/850;
    dst[i]=over(dst[i],color,a);
   }
  }
 }
}
static void paint(HDC dc){
 int bg=dark?0x191a25:0xffffff,fg=dark?0xfafaff:0x202131,mut=dark?0xa9aac0:0x6a6b80,ac=dark?0xb7a6ff:0x6546d8,soft=dark?0x28283b:0xf1edff;
 bg=tone(0,bg);fg=tone(1,fg);mut=tone(2,mut);ac=tone(3,ac);soft=tone(4,soft);
 int footer=calendar?213:213-(3-rows)*56;
 int m=sel/100%100;wchar_t s[650];
 box(dc,0,0,522,250,0,bg);if(calendar)box(dc,278,22,1,204,0,dark?0x363648:0xe9e8f1);
 label(dc,active,15,12,85,24,wcslen(active)>8?12:14,ac,1);
 label(dc,L"⌄",96,9,15,24,14,ac,1);
 swprintf(s,650,L"%d %ls",sel%100,gen[m]);
 box(dc,115,10,145,30,26,soft);
 for(int i=0;i<=limit;i++){
  int step=limit==3?35:47,x=117+i*step;
  if(groupFilter==i)box(dc,x,12,step,26,24,ac);
  label(dc,!i&&limit==3?L"Все":filterLabels[i],x,12,step,26,13,groupFilter==i?bg:mut,3);
 }
 if(!count&&!calendar&&rows<3){label(dc,known?L"Пар нет":L"Нет данных",19,49,239,45,17,fg,3);}
 else if(!count){
  box(dc,19,49,239,147,36,soft);box(dc,117,68,39,39,39,ac);box(dc,130,61,34,34,34,soft);
  label(dc,L"✦",145,68,22,21,15,ac,3);
  label(dc,known?L"Пар нет":L"Нет данных",22,112,232,31,21,fg,3);
  label(dc,L"Открыть расписание  ↗",22,147,232,25,13,mut,2);
 }
 for(int i=0;i<rows&&i+off<count;i++){
  const Lesson *l=&lessons[i+off];
  int y=46+i*56;
  int color=l->group==1?ac:l->group==2?(dark?0x65dbca:0x08776f):mut;
  if(l->group)color=tone(7+l->group,color);
  box(dc,18,y+4,3,42,3,color);
  label(dc,times[slots[i+off]],28,y+1,48,21,14,fg,1);
  label(dc,shortTitle(l->subject),90,y+1,179,21,13,fg,1);
  if(l->group)swprintf(s,650,L"%d п/г · %ls",l->group,shortKind(l->type));
  else swprintf(s,650,L"%ls",*l->type?l->type:L"Общая");
  label(dc,s,28,y+23,61,21,11,color,1);
  swprintf(s,650,L"%ls%ls%ls",teachers?l->teacher:L"",teachers&&rooms&&*l->teacher&&*l->room?L"  ·  ":L"",rooms?l->room:L"");
  label(dc,s,90,y+23,179,21,12,mut,0);
 }
 int wd;date(sel/10000,m,sel%100,&wd);
 swprintf(s,650,L"%ls, %d %ls",sel==today?L"Сегодня":week[wd],sel%100,gen[m]);
 label(dc,job&&!appearanceOpen?L"Обновление…":failed?L"Сохранённые данные":s,20,footer,181,23,12,mut,0);
 if(count>rows){swprintf(s,650,L"‹  %d/%d  ›",off+1,count-rows+1);label(dc,s,198,footer-2,70,26,15,ac,3);}
 if(!calendar)return;
 swprintf(s,650,L"%ls %d",months[m],sel/10000);label(dc,s,294,12,147,26,15,fg,1);
 label(dc,L"‹",438,9,32,29,24,ac,3);label(dc,L"›",472,9,32,29,24,ac,3);
 for(int i=0;i<7;i++)label(dc,week[i],290+i*30,46,30,18,11,mut,3);
 for(int i=0;i<42;i++){
  int d=grid[i],x=290+i%7*30,y=70+i/7*27;int has=hasLessons(d);
  if(d==sel||d==today)box(dc,x+3,y,24,24,24,d==sel?(d==today?tone(6,ac):ac):soft);
  swprintf(s,650,L"%d",d%100);
  label(dc,s,x,y,30,23,12,d==sel?bg:d/100%100!=m?(dark?0x65657c:0xbdbcca):d==today?tone(6,ac):tone(5,fg),2|(d==sel||has));
  if(has&&d!=sel)box(dc,x+14,y+21,3,3,3,tone(7,ac));
 }
}

static BOOL composited;
static HBITMAP surface(int w,int h,int bits,void **p){
 struct { BITMAPINFOHEADER header; RGBQUAD colors[256]; } bi={0};
 bi.header.biSize=sizeof(BITMAPINFOHEADER);bi.header.biWidth=w;bi.header.biHeight=-h;
 bi.header.biPlanes=1;bi.header.biBitCount=bits;bi.header.biCompression=BI_RGB;
 if(bits==8)for(int i=0;i<256;i++)bi.colors[i]=(RGBQUAD){i,i,i,0};
 return CreateDIBSection(NULL,(BITMAPINFO*)&bi,DIB_RGB_COLORS,p,NULL,0);
}
static BOOL drawFrame(HDC output,BOOL alpha){
 width=cardWidth();height=cardHeight();
 scale=dpi<=96?5:(dpi<=144?4:(dpi<=192?3:2));
 maskStride=(px(242)*scale+3)&~3;maskRows=px(48)*scale;
 HDC frame=CreateCompatibleDC(NULL),mask=CreateCompatibleDC(NULL);
 HBITMAP bg=surface(width,height,32,(void**)&pixels),text=surface(maskStride,maskRows,8,(void**)&maskBits);
 BOOL ok=FALSE;
 if(frame&&mask&&bg&&text){
  HGDIOBJ ob=SelectObject(frame,bg),ot=SelectObject(mask,text);
  SetTextColor(mask,RGB(255,255,255));SetBkMode(mask,TRANSPARENT);
  paint(mask);
  if(alpha)corners();
  SelectObject(mask,ot);
  for(int i=0;i<2;i++)for(int j=0;j<28;j++)if(fonts[i][j]){DeleteObject(fonts[i][j]);fonts[i][j]=NULL;}
#ifdef PREVIEW
  char file[80];if(zoom!=100)snprintf(file,sizeof file,"style-%d-%d-%d-%d.bgra",zoom,calendar,rows,sel);else snprintf(file,sizeof file,"render-%d-%d-%d-%d.bgra",dpi,dark,sel,groupFilter);
  FILE *dest=fopen(file,"wb");if(dest){fwrite(pixels,4,width*height,dest);fclose(dest);ok=TRUE;}
#else
  if(alpha){
   POINT zero={0,0};SIZE dims={width,height};
   BLENDFUNCTION blend={AC_SRC_OVER,0,(BYTE)MulDiv(opacity,255,100),AC_SRC_ALPHA};
   ok=UpdateLayeredWindow(win,NULL,NULL,&dims,frame,&zero,0,&blend,ULW_ALPHA);
  }else if(output)ok=BitBlt(output,0,0,width,height,frame,0,0,SRCCOPY);
#endif
  SelectObject(frame,ob);
 }
 if(text)DeleteObject(text);if(bg)DeleteObject(bg);
 if(mask)DeleteDC(mask);if(frame)DeleteDC(frame);
 pixels=NULL;maskBits=NULL;return ok;
}
static void redraw(void){
 if(!win)return;
 if(composited&&drawFrame(NULL,TRUE))return;
 if(composited){
  composited=FALSE;
  SetWindowLongPtr(win,GWL_EXSTYLE,GetWindowLongPtr(win,GWL_EXSTYLE)&~WS_EX_LAYERED);
 }
 SetWindowRgn(win,CreateRoundRectRgn(0,0,cardWidth()+1,cardHeight()+1,px(radiusSetting*2),px(radiusSetting*2)),TRUE);
 InvalidateRect(win,NULL,FALSE);
}

static void update(int selectGroup){
 if(job)return;appearanceOpen=selectGroup==2;if(!appearanceOpen)checked=time(NULL);
 STARTUPINFOW st={sizeof(st)};PROCESS_INFORMATION pi={0};
 wchar_t cmd[80]=L"Update.exe --pick";if(appearanceOpen)wcscpy(cmd,dark?L"Update.exe --appearance dark":L"Update.exe --appearance light");
 if(CreateProcess(app,selectGroup?cmd:NULL,NULL,NULL,FALSE,CREATE_NO_WINDOW,NULL,NULL,&st,&pi)){
  CloseHandle(pi.hThread);job=pi.hProcess;SetTimer(host,2,1000,NULL);
 }else failed=1;if(win)redraw();
}
static void openSite(){wchar_t url[200];swprintf(url,200,L"%ls?group=%ls",SITE,active);ShellExecute(win,L"open",url,NULL,NULL,SW_SHOWNORMAL);}
static void reveal(){hidden=0;attach();if(win)SetWindowPos(win,HWND_TOP,0,0,0,0,SWP_SHOWWINDOW|SWP_NOACTIVATE|SWP_NOMOVE|SWP_NOSIZE);}
static void toggle(){if(hidden)reveal();else{hidden=1;if(win)ShowWindow(win,SW_HIDE);}}
static void choose(int group){
 if(group<0||group>limit||group==groupFilter)return;
 groupFilter=group;pick(sel);save();
 FILE *f=_wfopen(subPath,L"w");if(f){fprintf(f,"%d",group);fclose(f);}
}
static void menu(){
 HMENU h=CreatePopupMenu();int visible=!hidden;
 AppendMenu(h,0,1,visible?L"Скрыть виджет":L"Показать виджет");
 AppendMenu(h,0,2,L"Сегодня");AppendMenu(h,0,3,L"Открыть расписание");
 AppendMenu(h,MF_SEPARATOR,0,NULL);
 AppendMenu(h,job?MF_GRAYED:0,7,L"Сменить группу…");
 AppendMenu(h,0,10,limit==3?L"Все подгруппы":L"Обе подгруппы");
 AppendMenu(h,0,11,L"1-я подгруппа");
 AppendMenu(h,0,12,L"2-я подгруппа");
 if(limit==3)AppendMenu(h,0,13,L"3-я подгруппа");
 CheckMenuRadioItem(h,10,10+limit,10+groupFilter,MF_BYCOMMAND);
 AppendMenu(h,MF_SEPARATOR,0,NULL);
 AppendMenu(h,job?MF_GRAYED:0,4,L"Обновить сейчас");AppendMenu(h,job?MF_GRAYED:0,8,L"Внешний вид…");if(palette[0]<0)AppendMenu(h,dark?MF_CHECKED:0,5,L"Тёмная тема");
 AppendMenu(h,MF_SEPARATOR,0,NULL);AppendMenu(h,0,6,L"Выход");
 POINT p;GetCursorPos(&p);SetForegroundWindow(host);
 int id=TrackPopupMenu(h,TPM_RETURNCMD|TPM_RIGHTBUTTON,p.x,p.y,0,host,NULL);
 DestroyMenu(h);PostMessage(host,WM_NULL,0,0);
 if(id==8)update(2);
 if(id==7)update(1);
 if(id>=10&&id<=13)choose(id-10);
 if(id==1)toggle();
 if(id==2){pick(today);reveal();}
 if(id==3)openSite();if(id==4)update(0);
 if(id==5&&win){dark=!dark;save();redraw();}
 if(id==6)DestroyWindow(host);
}
static HICON icon(){
 DWORD rgb[32*32];BYTE mask[128]={0};
 for(int y=0;y<32;y++)for(int x=0;x<32;x++){
 int a=min(x,31-x),b=min(y,31-y);
 rgb[32*y+x]=(a<7&&b<7&&(7-a)*(7-a)+(7-b)*(7-b)>49)?0:
 ((x>=6&&x<26&&y>=8&&y<=24&&((y<=10)||(y>=13&&y<24)))||((x==10||x==21)&&y>4&&y<9))?0xffffffff:0xff8163ef;
 if(y>=13&&y<24&&x>=6&&x<26&&((x-6)%7<2||(y-13)%5<2))rgb[32*y+x]=0xff8163ef;
 }
 return CreateIcon(GetModuleHandle(NULL),32,32,1,32,mask,(BYTE*)rgb);
}
static void shift(int n){if(tip)SendMessage(tip,TTM_POP,0,0);hover=-2;off=max(0,min(count-rows,off+n));redraw();}
static POINT drag,org;static int moving;
static TOOLINFO ti;
static LRESULT CALLBACK cardProc(HWND h,UINT msg,WPARAM wp,LPARAM lp){
 int x=MulDiv(GET_X_LPARAM(lp),96000,9*dpi*zoom),y=MulDiv(GET_Y_LPARAM(lp),96000,9*dpi*zoom);
 switch(msg){
 case WM_ERASEBKGND:return 1;
 case WM_PAINT:{
  PAINTSTRUCT ps;HDC dc=BeginPaint(h,&ps);if(!composited)drawFrame(dc,FALSE);EndPaint(h,&ps);return 0;}
 case WM_RBUTTONUP:case WM_CONTEXTMENU:PostMessage(host,WM_APP+20,0,0);return 0;
 case WM_LBUTTONDOWN:{RECT r;GetWindowRect(h,&r);org.x=r.left;org.y=r.top;ScreenToClient(GetParent(h),&org);GetCursorPos(&drag);moving=0;SetCapture(h);return 0;}
 case WM_MOUSEMOVE:{
  if(GetCapture()==h){POINT p;GetCursorPos(&p);int dx=p.x-drag.x,dy=p.y-drag.y;
   if(abs(dx)+abs(dy)>4)moving=1;
   if(moving&&!locked)SetWindowPos(h,NULL,org.x+dx,org.y+dy,0,0,SWP_NOZORDER|SWP_NOSIZE);
  }else if(tip){
   int i=x>=18&&x<278&&y>=46&&y<46+56*rows?(y-46)/56+off:-1;if(i>=count)i=-1;
   if(i!=hover){hover=i;ti.lpszText=i<0?L"":lines[i];SendMessage(tip,TTM_UPDATETIPTEXT,0,(LPARAM)&ti);}
  }return 0;}
 case WM_LBUTTONUP:
  if(GetCapture()!=h)return 0;ReleaseCapture();if(moving){save();return 0;}
  if(x>=284){
   if(y<49){if(x>437)pick(date(sel/10000,sel/100%100+(x<472?-1:1),1,NULL));else pick(today);}
   else if(y>=70&&y<232&&x>=290&&x<500)pick(grid[(y-70)/27*7+(x-290)/30]);
  }else if(y>=7&&y<=43&&x>=115&&x<260)choose(min(limit,(x-115)*(limit+1)/145));else if(x<115&&y<43)update(1);else if(y<47)pick(today);else if(y>=(calendar?213:213-(3-rows)*56)&&x>198)shift(x<237?-1:1);else openSite();return 0;
 case WM_MOUSEWHEEL:shift(GET_WHEEL_DELTA_WPARAM(wp)>0?-1:1);return 0;

 case WM_DESTROY:if(h==win){win=NULL;hover=-1;if(tip&&IsWindow(tip))DestroyWindow(tip);tip=NULL;if(!quitting)SetTimer(host,5,1200,NULL);}return 0;
 }
 return DefWindowProc(h,msg,wp,lp);
}
// Only the card is a child. The hidden, independent owner handles the tray and Explorer restarts.
static HWND desktopView(void){
 HWND shell=GetShellWindow();if(!shell)return NULL;
 HWND view=FindWindowEx(shell,NULL,L"SHELLDLL_DefView",NULL);
 DWORD owner=0;GetWindowThreadProcessId(shell,&owner);
 for(HWND w=NULL;!view&&(w=FindWindowEx(NULL,w,L"WorkerW",NULL))!=NULL;){
  DWORD pid=0;GetWindowThreadProcessId(w,&pid);
  if(pid==owner&&IsWindowVisible(w))view=FindWindowEx(w,NULL,L"SHELLDLL_DefView",NULL);
 }
 return view;
}
static void attach(void){
 if(quitting)return;
 HWND parent=desktopView();
 if(!parent){SetTimer(host,5,1500,NULL);return;}
 if(win&&IsWindow(win)&&GetParent(win)==parent){KillTimer(host,5);return;}
 if(win&&IsWindow(win))DestroyWindow(win);
 POINT pt={leftPos,topPos};ScreenToClient(parent,&pt);
 composited=TRUE;
 win=CreateWindowEx(WS_EX_LAYERED|WS_EX_NOPARENTNOTIFY,L"IIB251DesktopCard",L"ИИб-251 · Расписание",
      WS_CHILD|WS_CLIPSIBLINGS,pt.x,pt.y,cardWidth(),cardHeight(),parent,NULL,GetModuleHandle(NULL),NULL);
 if(!win){composited=FALSE;win=CreateWindowEx(WS_EX_NOPARENTNOTIFY,L"IIB251DesktopCard",L"ИИб-251 · Расписание",WS_CHILD|WS_CLIPSIBLINGS,pt.x,pt.y,cardWidth(),cardHeight(),parent,NULL,GetModuleHandle(NULL),NULL);}
 if(!win){SetTimer(host,5,2000,NULL);return;}
 KillTimer(host,5);
 redraw();
 tip=CreateWindowEx(WS_EX_TOPMOST,TOOLTIPS_CLASS,NULL,WS_POPUP|TTS_ALWAYSTIP|TTS_NOPREFIX,0,0,0,0,host,NULL,GetModuleHandle(NULL),NULL);
 ti.cbSize=sizeof(ti);ti.uFlags=TTF_SUBCLASS;ti.hwnd=win;ti.uId=1;GetClientRect(win,&ti.rect);ti.lpszText=L"";
 SendMessage(tip,TTM_ADDTOOL,0,(LPARAM)&ti);
 SendMessage(tip,TTM_SETMAXTIPWIDTH,0,px(330));
 if(!hidden){SetWindowPos(win,HWND_TOP,0,0,0,0,SWP_SHOWWINDOW|SWP_NOACTIVATE|SWP_NOMOVE|SWP_NOSIZE);UpdateWindow(win);}
}
static LRESULT CALLBACK control(HWND h,UINT msg,WPARAM wp,LPARAM lp){
 if(restart&&msg==restart){if(!Shell_NotifyIcon(NIM_ADD,&ni))SetTimer(h,3,3000,NULL);SetTimer(h,5,800,NULL);return 0;}
 switch(msg){
 case WM_APP+31:{
  RECT r={0};if(win)GetWindowRect(win,&r);style();off=0;
  if(win){
   MONITORINFO mi={sizeof(mi)};GetMonitorInfo(MonitorFromWindow(win,MONITOR_DEFAULTTONEAREST),&mi);
   POINT pt={max(mi.rcWork.left,min(r.right,mi.rcWork.right)-cardWidth()),max(mi.rcWork.top,min(r.top,mi.rcWork.bottom-cardHeight()))};
   leftPos=pt.x;topPos=pt.y;ScreenToClient(GetParent(win),&pt);
   SetWindowPos(win,NULL,pt.x,pt.y,cardWidth(),cardHeight(),SWP_NOZORDER|SWP_NOACTIVATE);
   GetClientRect(win,&ti.rect);SendMessage(tip,TTM_NEWTOOLRECT,0,(LPARAM)&ti);
   redraw();
  }
  return 0;}
 case SHOWME:reveal();return 0;
 case WM_APP+20:menu();return 0;
 case TRAY:if(lp==WM_LBUTTONUP)toggle();if(lp==WM_RBUTTONUP)menu();return 0;
 case WM_DISPLAYCHANGE: SetTimer(h,5,1000,NULL);return 0;
 case WM_TIMER:
  if(wp==5)attach();
  if(wp==2&&job&&WaitForSingleObject(job,0)==WAIT_OBJECT_0){
   DWORD result;GetExitCodeProcess(job,&result);CloseHandle(job);job=NULL;if(!appearanceOpen)failed=result==1||result==3;appearanceOpen=0;KillTimer(h,2);
   if(result==0||result==3){
    wchar_t prev[32];wcscpy(prev,active);activeGroup();load();
    if(wcscmp(prev,active)){restoreFilter(0);pick(sel);}
    swprintf(ni.szTip,128,L"%ls · Расписание",active);Shell_NotifyIcon(NIM_MODIFY,&ni);
   }
   if(win)redraw();
  }
  if(wp==3&&(Shell_NotifyIcon(NIM_ADD,&ni)||Shell_NotifyIcon(NIM_MODIFY,&ni)))KillTimer(h,3);
  if(wp==1){attach();int n=now();if(n!=today){int follow=sel==today;today=n;pick(follow?n:sel);}
   if(time(NULL)-checked>=10800)update(0);}
  return 0;
 case WM_DESTROY:quitting=1;if(win)DestroyWindow(win);Shell_NotifyIcon(NIM_DELETE,&ni);DestroyIcon(ni.hIcon);PostQuitMessage(0);return 0;
 }
 return DefWindowProc(h,msg,wp,lp);
}
int WINAPI WinMain(HINSTANCE inst,HINSTANCE prev,LPSTR args,int show){
 SetProcessDPIAware();
#ifdef PREVIEW
 today=sel=20261227;load();
 // Write the actual on-screen records for comparison with the website, including empty days.
 FILE *check=fopen("filtered.tsv","wb");if(!check)return 2;
 for(groupFilter=0;groupFilter<3;groupFilter++){
  for(wchar_t *p=data;*p;p=nextEntry(p)){
   if(isEntry(p))continue;
   int year,month,day;
   if(swscanf(p,L"%d-%d-%d",&year,&month,&day)!=3)return 3;
   pick(year*10000+month*100+day);
   if(!known||hasLessons(sel)!=(count!=0))return 4;
   fprintf(check,"%04d-%02d-%02d\n",year,month,day);
   for(int j=0;j<count;j++){
    Lesson *l=&lessons[j];char text[3000];wchar_t row[700];
    swprintf(row,700,L"%d\t%d\t%ls\t%ls\t%ls\t%ls\n",slots[j],l->group,l->type,l->subject,l->teacher,l->room);
    if(!WideCharToMultiByte(CP_UTF8,0,row,-1,text,sizeof text,NULL,NULL))return 5;
    fputs(text,check);
   }
  }
  for(int i=0;i<4;i++){dpi=96+24*i;for(dark=0;dark<2;dark++)for(int d=14;d<=27;d++){
   pick(20261200+d);if(!drawFrame(NULL,TRUE))return 1;
  }}
 }
 fclose(check);
 // Exercise both ends of each range, with and without a calendar.
 dpi=96;groupFilter=0;
 for(int i=0;i<2;i++){
  zoom=i?150:75;textScale=i?115:85;radiusSetting=i?32:0;teachers=i;rooms=!i;
  for(calendar=0;calendar<2;calendar++)for(rows=1;rows<=3;rows++){
   for(int day=14;day<=16;day++){pick(20261200+day);if(!drawFrame(NULL,TRUE))return 6;}
  }
 }
 return 0;
#endif
 HANDLE mutex=CreateMutex(NULL,FALSE,L"Local\\IIB251ControllerV3");
 if(GetLastError()==ERROR_ALREADY_EXISTS){HWND other=FindWindow(L"IIB251ControllerV3",NULL);if(other){DWORD pid;GetWindowThreadProcessId(other,&pid);AllowSetForegroundWindow(pid);PostMessage(other,SHOWME,0,0);}return 0;}
 HDC screen=GetDC(NULL);dpi=GetDeviceCaps(screen,LOGPIXELSX);ReleaseDC(NULL,screen);
 GetEnvironmentVariable(L"LOCALAPPDATA",dir,990);wcscat(dir,L"\\IIB251Widget");CreateDirectory(dir,NULL);
 swprintf(prefs,1100,L"%ls\\settings.txt",dir);swprintf(cache,1100,L"%ls\\days-v2.tsv",dir);
 GetModuleFileName(NULL,app,1080);wcscpy(wcsrchr(app,L'\\')+1,L"Update.exe");
 style();today=sel=now();activeGroup();load();
 RECT area;SystemParametersInfo(SPI_GETWORKAREA,0,&area,0);
 int x=area.right-px(542),y=area.top+px(22);
 FILE *f=_wfopen(prefs,L"r");if(f){int a,b;char val[16];if(fscanf(f,"%d%d%15s",&a,&b,val)==3){
  a+=MulDiv(520,dpi,96)-cardWidth();RECT rr={a,b,a+cardWidth(),b+cardHeight()};if(MonitorFromRect(&rr,MONITOR_DEFAULTTONULL)){x=a;y=b;}dark=val[0]=='T';int choice=0;if(fscanf(f,"%d",&choice)==1&&choice>=0&&choice<=2)groupFilter=choice;}fclose(f);}

 leftPos=x;topPos=y;restoreFilter(!wcscmp(active,L"ИИб-251")?groupFilter:0);pick(sel);InitCommonControls();
 WNDCLASS wc={0};wc.lpfnWndProc=cardProc;wc.hInstance=inst;wc.lpszClassName=L"IIB251DesktopCard";wc.hCursor=LoadCursor(NULL,IDC_ARROW);RegisterClass(&wc);
 wc.lpszClassName=L"IIB251ControllerV3";wc.lpfnWndProc=control;RegisterClass(&wc);
 host=CreateWindowEx(WS_EX_TOOLWINDOW,wc.lpszClassName,L"ИИб-251 · Расписание",WS_POPUP,0,0,0,0,NULL,NULL,inst,NULL);
 if(!host)return 1;
 restart=RegisterWindowMessage(L"TaskbarCreated");ni.cbSize=sizeof(ni);ni.hWnd=host;ni.uID=1;ni.uFlags=NIF_ICON|NIF_MESSAGE|NIF_TIP;ni.uCallbackMessage=TRAY;ni.hIcon=icon();swprintf(ni.szTip,128,L"%ls · Расписание",active);
 if(!Shell_NotifyIcon(NIM_ADD,&ni))SetTimer(host,3,3000,NULL);


 attach();
 SetTimer(host,1,60000,NULL);
 WIN32_FILE_ATTRIBUTE_DATA fa;
 if(GetFileAttributesEx(cache,GetFileExInfoStandard,&fa)){ULARGE_INTEGER u;u.LowPart=fa.ftLastWriteTime.dwLowDateTime;u.HighPart=fa.ftLastWriteTime.dwHighDateTime;checked=u.QuadPart/10000000-11644473600LL;}
 PostMessage(host,WM_TIMER,1,0);
 MSG msg;while(GetMessage(&msg,NULL,0,0)>0){TranslateMessage(&msg);DispatchMessage(&msg);}

 CloseHandle(mutex);return 0;
}
