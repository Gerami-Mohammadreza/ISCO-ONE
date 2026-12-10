package ir.isco.one;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.net.http.SslError;
import android.os.*;
import android.print.PrintManager;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG=0xff101b29, CARD=0xff192b3d, FG=0xffedf5ff, MUTED=0xff9caec2, GREEN=0xff53d7ba, BLUE=0xff83afff;
    private static final int PICK=720;
    private final String[] defaults={"http://192.168.100.132:8000", "http://192.168.100.132:8001"};
    private final String[] base=new String[2];
    private final WebView[] web=new WebView[2];
    private final boolean[] started=new boolean[2], failed=new boolean[2];
    private final int[] progress={0,0};
    private final String[] lastUrl=new String[2];
    private final TextView[] status=new TextView[2];
    private final ExecutorService checks=Executors.newFixedThreadPool(2);
    private SharedPreferences prefs;
    private FrameLayout content;
    private LinearLayout home, nav, error;
    private TextView title, subtitle, errorText;
    private ProgressBar loading;
    private ValueCallback<Uri[]> picker;
    private int active=-1, probeGeneration=0;
    private boolean expanded=false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("isco_preferences",MODE_PRIVATE);
        for(int i=0;i<2;i++) base[i]=prefs.getString("base"+i,defaults[i]);
        getWindow().setStatusBarColor(BG); getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        if(Build.VERSION.SDK_INT>=35) {
            root.setOnApplyWindowInsetsListener((v,insets)->{
                android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                android.graphics.Insets ime=insets.getInsets(WindowInsets.Type.ime());
                v.setPadding(bars.left,bars.top,bars.right,Math.max(bars.bottom,ime.bottom)); return insets;
            });
        }
        LinearLayout header=new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL); header.setPadding(dp(14),dp(10),dp(10),dp(9));
        TextView mark=text("▥",27,GREEN,true); header.addView(mark,new LinearLayout.LayoutParams(dp(42),dp(46)));
        LinearLayout labels=new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
        title=text("ISCO ONE",21,FG,true); subtitle=text("INDUSTRIAL WORKSPACE",10,MUTED,false); labels.addView(title); labels.addView(subtitle);
        header.addView(labels,new LinearLayout.LayoutParams(0,-2,1));
        TextView reload=control("↻",24); reload.setContentDescription("تازه‌سازی"); reload.setOnClickListener(v->refresh()); header.addView(reload,new LinearLayout.LayoutParams(dp(45),dp(45)));
        TextView menu=control("⋮",27); menu.setContentDescription("تنظیمات و امکانات"); menu.setOnClickListener(v->menu(v)); header.addView(menu,new LinearLayout.LayoutParams(dp(45),dp(45)));
        root.addView(header);
        loading=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal); loading.setMax(100); loading.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN)); root.addView(loading,new LinearLayout.LayoutParams(-1,dp(3))); loading.setVisibility(View.INVISIBLE);
        content=new FrameLayout(this); root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        for(int i=0;i<2;i++){ web[i]=makeWeb(i); content.addView(web[i],new FrameLayout.LayoutParams(-1,-1)); web[i].setVisibility(View.GONE); }
        ScrollView scroll=new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        home=new LinearLayout(this); home.setOrientation(LinearLayout.VERTICAL); home.setPadding(dp(19),dp(20),dp(19),dp(24)); scroll.addView(home); scroll.setTag("home"); content.addView(scroll);
        populateHome();
        error=new LinearLayout(this); error.setOrientation(LinearLayout.VERTICAL); error.setGravity(Gravity.CENTER); error.setPadding(dp(30),dp(30),dp(30),dp(30)); error.setBackgroundColor(BG);
        TextView alert=text("!",48,GREEN,true); error.addView(alert); errorText=text("ارتباط با سامانه برقرار نشد",20,FG,true); errorText.setGravity(Gravity.CENTER); error.addView(errorText);
        TextView tip=text("اتصال به شبکه کارخانه یا VPN سازمانی را بررسی کنید.",14,MUTED,false); tip.setGravity(Gravity.CENTER); tip.setPadding(0,dp(12),0,dp(20)); error.addView(tip);
        TextView retry=button("تلاش مجدد",GREEN,BG); retry.setOnClickListener(v->refresh()); error.addView(retry,new LinearLayout.LayoutParams(-1,dp(50))); content.addView(error,new FrameLayout.LayoutParams(-1,-1)); error.setVisibility(View.GONE);
        nav=new LinearLayout(this); nav.setPadding(dp(8),dp(6),dp(8),dp(8)); root.addView(nav,new LinearLayout.LayoutParams(-1,dp(71)));
        setContentView(root); select(-1,null);
    }
    private int dp(float d){return (int)(d*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
    private TextView control(String s,int size){TextView t=text(s,size,FG,true);t.setGravity(Gravity.CENTER);return t;}
    private TextView button(String s,int color,int fg){TextView t=text(s,15,fg,true);t.setGravity(Gravity.CENTER);t.setBackground(bg(color,13));t.setPadding(dp(10),dp(8),dp(10),dp(8));return t;}
    private void spacer(LinearLayout parent,int h){parent.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
    private void populateHome(){
        home.removeAllViews();
        TextView greeting=text("مرکز عملیات ISCO",26,FG,true);greeting.setGravity(Gravity.RIGHT);home.addView(greeting);
        TextView intro=text("دسترسی یکپارچه به تولید و فروش",14,MUTED,false);intro.setGravity(Gravity.RIGHT);home.addView(intro);spacer(home,24);
        serviceCard(0,"PRODUCTION / 01","سامانه تولید و عملیات","داشبورد، گزارش، پروژه‌ها و کنترل کیفیت",GREEN);
        spacer(home,13);serviceCard(1,"SALES / 02","سامانه فروش و استعلام","استعلام‌ها، پیشنهادهای مالی و پیگیری",BLUE);spacer(home,24);
        TextView quick=text("دسترسی سریع",18,FG,true);quick.setGravity(Gravity.RIGHT);home.addView(quick);spacer(home,12);
        String[] names={"ثبت گزارش تولید","پیگیری پروژه‌ها","اتوماسیون","کنترل کیفیت","برنامه واحدها","استعلام فروش"};
        String[] paths={"/","/projects","/automation","/quality-control","/unit-program","/"};
        for(int row=0;row<3;row++){
            LinearLayout line=new LinearLayout(this);line.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
            for(int col=0;col<2;col++){final int k=row*2+col;TextView b=button(names[k],CARD,FG);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(58),1);lp.setMargins(dp(4),dp(4),dp(4),dp(4));line.addView(b,lp);b.setOnClickListener(v->select(k==5?1:0,paths[k]));}home.addView(line);
        }
        spacer(home,20);TextView foot=text("ISCO ONE  •  v1.0  /  شبکه سازمانی",11,MUTED,false);foot.setGravity(Gravity.CENTER);home.addView(foot);
    }
    private void serviceCard(int i,String code,String name,String desc,int color){
        LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(18),dp(16),dp(18),dp(16));c.setBackground(bg(CARD,20));
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);TextView id=text(code,12,color,true);line.addView(id,new LinearLayout.LayoutParams(0,-2,1));status[i]=text("بررسی نشده",11,MUTED,true);line.addView(status[i]);c.addView(line);spacer(c,13);
        TextView h=text(name,22,FG,true);h.setGravity(Gravity.RIGHT);c.addView(h);TextView d=text(desc,13,MUTED,false);d.setGravity(Gravity.RIGHT);c.addView(d);spacer(c,14);
        TextView open=button("ورود به سامانه  ‹",color,BG);c.addView(open,new LinearLayout.LayoutParams(-1,dp(48)));open.setOnClickListener(v->select(i,null));home.addView(c,new LinearLayout.LayoutParams(-1,-2));
    }
    private void drawNav(){nav.removeAllViews();String[] labels={"⌂\nخانه","▥\nتولید","▤\nفروش"};for(int k=0;k<3;k++){final int i=k-1;TextView b=button(labels[k],active==i?CARD:BG,active==i?GREEN:MUTED);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,1);p.setMargins(dp(3),0,dp(3),0);nav.addView(b,p);b.setOnClickListener(v->select(i,null));}}
    private void select(int i,String path){
        active=i;content.findViewWithTag("home").setVisibility(i<0?View.VISIBLE:View.GONE);
        for(int k=0;k<2;k++)web[k].setVisibility(k==i?View.VISIBLE:View.GONE);
        title.setText(i<0?"ISCO ONE":i==0?"ISCO PRODUCTION":"ISCO SALES");subtitle.setText(i<0?"INDUSTRIAL WORKSPACE":i==0?"سامانه تولید و عملیات":"سامانه فروش و استعلام");
        if(i>=0){if(path!=null||!started[i]){started[i]=true;load(i,base[i]+(path==null?(i==0?"/dashboard":"/"):path));}render();}else{error.setVisibility(View.GONE);loading.setVisibility(View.INVISIBLE);probe();}
        drawNav();
    }
    private void load(int i,String url){failed[i]=false;lastUrl[i]=url;progress[i]=0;web[i].loadUrl(url);render();}
    private void render(){if(active<0)return;error.setVisibility(failed[active]?View.VISIBLE:View.GONE);loading.setProgress(progress[active]);loading.setVisibility(!failed[active]&&progress[active]<100?View.VISIBLE:View.INVISIBLE);}
    private void refresh(){if(active<0){probe();return;}if(failed[active])load(active,lastUrl[active]==null?base[active]:lastUrl[active]);else web[active].reload();}
    private boolean allowed(int i,String url){try{Uri a=Uri.parse(url),b=Uri.parse(base[i]);return a.getUserInfo()==null&&a.getScheme()!=null&&a.getScheme().equalsIgnoreCase(b.getScheme())&&a.getHost()!=null&&a.getHost().equalsIgnoreCase(b.getHost())&&port(a)==port(b);}catch(Exception e){return false;}}
    private int port(Uri u){return u.getPort()!=-1?u.getPort():"https".equalsIgnoreCase(u.getScheme())?443:80;}
    private WebView makeWeb(final int i){
        WebView w=new WebView(this);w.setBackgroundColor(Color.WHITE);w.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        WebSettings s=w.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setAllowFileAccess(false);s.setAllowContentAccess(true);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);s.setSupportZoom(true);s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);s.setJavaScriptCanOpenWindowsAutomatically(false);s.setSupportMultipleWindows(false);s.setCacheMode(WebSettings.LOAD_DEFAULT);
        CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(w,false);
        w.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){if(!r.isForMainFrame())return false;String url=r.getUrl().toString();if(allowed(i,url))return false;if(allowed(1-i,url)){select(1-i,null);load(1-i,url);}else Toast.makeText(MainActivity.this,"لینک خارج از سامانه مجاز نیست",Toast.LENGTH_SHORT).show();return true;}
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap icon){if(allowed(i,url)){lastUrl[i]=url;failed[i]=false;}render();}
            @Override public void onPageFinished(WebView v,String url){CookieManager.getInstance().flush();render();}
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame()){failed[i]=true;render();}}
            @Override public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){if(r.isForMainFrame()&&e.getStatusCode()>=500){failed[i]=true;render();}}
            @Override public void onReceivedSslError(WebView v,SslErrorHandler h,SslError e){h.cancel();failed[i]=true;render();}
        });
        w.setWebChromeClient(new WebChromeClient(){
            @Override public void onProgressChanged(WebView view,int p){progress[i]=p;render();}
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(picker!=null)picker.onReceiveValue(null);picker=callback;
                if(!allowed(i,view.getUrl())){picker.onReceiveValue(null);picker=null;return true;}
                try{startActivityForResult(params.createIntent(),PICK);}catch(Exception e){picker.onReceiveValue(null);picker=null;Toast.makeText(MainActivity.this,"انتخاب فایل در دسترس نیست",Toast.LENGTH_SHORT).show();}return true;
            }
            @Override public void onPermissionRequest(PermissionRequest r){r.deny();}
        });
        w.setDownloadListener((url,ua,disposition,mime,length)->download(i,url,ua,disposition,mime));return w;
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==PICK&&picker!=null){Uri[] uris=WebChromeClient.FileChooserParams.parseResult(result,data);if(uris!=null)for(Uri u:uris){if(!"content".equals(u.getScheme())||getPackageName().equals(u.getAuthority())){uris=null;break;}}picker.onReceiveValue(uris);picker=null;}}
    private void download(int i,String url,String ua,String disposition,String mime){
        if(!allowed(i,url)){Toast.makeText(this,"این نوع دانلود در نسخه اولیه پشتیبانی نمی‌شود",Toast.LENGTH_LONG).show();return;}
        try{String filename=URLUtil.guessFileName(url,disposition,mime).replaceAll("[/\\\\]","_");DownloadManager.Request r=new DownloadManager.Request(Uri.parse(url));r.setTitle(filename);r.setDescription("ISCO ONE");r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,filename);if(mime!=null&&!mime.isEmpty())r.setMimeType(mime);if(ua!=null)r.addRequestHeader("User-Agent",ua);String cookie=CookieManager.getInstance().getCookie(url);if(cookie!=null&&!cookie.isEmpty())r.addRequestHeader("Cookie",cookie);((DownloadManager)getSystemService(DOWNLOAD_SERVICE)).enqueue(r);Toast.makeText(this,"دانلود آغاز شد",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"شروع دانلود ناموفق بود",Toast.LENGTH_SHORT).show();}
    }
    private void probe(){final int generation=++probeGeneration;for(int i=0;i<2;i++){final int k=i;final String url=base[i];status[i].setText("در حال بررسی");status[i].setTextColor(MUTED);checks.execute(()->{int code=0;HttpURLConnection c=null;try{c=(HttpURLConnection)new URL(url+(k==0?"/health/live":"/login")).openConnection();c.setInstanceFollowRedirects(false);c.setConnectTimeout(3500);c.setReadTimeout(3500);code=c.getResponseCode();}catch(Exception ignored){}finally{if(c!=null)c.disconnect();}final int result=code;runOnUiThread(()->{if(generation!=probeGeneration||isFinishing())return;status[k].setText(result>=200&&result<400?"در دسترس":result==0?"بدون ارتباط":"خطای "+result);status[k].setTextColor(result>=200&&result<400?GREEN:MUTED);});});}}
    private void menu(View anchor){PopupMenu p=new PopupMenu(this,anchor);String[] items={"صفحه اصلی","تنظیم آدرس سامانه‌ها","چاپ / ذخیره PDF صفحه","حالت تمام‌صفحه / عادی","خروج از نشست‌های محلی"};for(int i=0;i<items.length;i++)p.getMenu().add(0,i,i,items[i]);p.setOnMenuItemClickListener(item->{switch(item.getItemId()){case 0:select(-1,null);break;case 1:settings();break;case 2:if(active>=0&&!failed[active])((PrintManager)getSystemService(PRINT_SERVICE)).print("ISCO document",web[active].createPrintDocumentAdapter("ISCO document"),null);break;case 3:expanded=!expanded;nav.setVisibility(expanded?View.GONE:View.VISIBLE);break;case 4:logout();break;}return true;});p.show();}
    private String validated(String raw){try{Uri u=Uri.parse(raw.trim());String scheme=u.getScheme(),host=u.getHost();if(host==null||u.getUserInfo()!=null||u.getQuery()!=null||u.getFragment()!=null||(u.getPath()!=null&&!u.getPath().isEmpty()&&!u.getPath().equals("/")))return null;if(!"https".equals(scheme)&&!("http".equals(scheme)&&"192.168.100.132".equals(host)))return null;if(u.getPort()>65535||u.getPort()==0)return null;return scheme+"://"+u.getEncodedAuthority();}catch(Exception e){return null;}}
    private void settings(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(dp(22),dp(8),dp(22),0);EditText[] fields=new EditText[2];for(int i=0;i<2;i++){l.addView(text(i==0?"آدرس تولید":"آدرس فروش",13,FG,true));fields[i]=new EditText(this);fields[i].setText(base[i]);fields[i].setSingleLine(true);fields[i].setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);fields[i].setTextDirection(View.TEXT_DIRECTION_LTR);l.addView(fields[i]);}l.addView(text("HTTP فقط برای IP داخلی کارخانه؛ سایر آدرس‌ها باید HTTPS باشند.",12,MUTED,false));AlertDialog d=new AlertDialog.Builder(this).setTitle("تنظیمات اتصال").setView(l).setNegativeButton("انصراف",null).setPositiveButton("ذخیره",null).create();d.setOnShowListener(x->d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String a=validated(fields[0].getText().toString()),b=validated(fields[1].getText().toString());if(a==null||b==null||a.equals(b)){Toast.makeText(this,"دو آدرس معتبر و متفاوت وارد کنید",Toast.LENGTH_LONG).show();return;}base[0]=a;base[1]=b;prefs.edit().putString("base0",a).putString("base1",b).apply();for(int i=0;i<2;i++){web[i].stopLoading();web[i].loadUrl("about:blank");web[i].clearHistory();started[i]=false;failed[i]=false;}select(-1,null);d.dismiss();}));d.show();}
    private void logout(){new AlertDialog.Builder(this).setTitle("خروج از حساب‌ها").setMessage("کوکی ورود هر دو سامانه از این گوشی پاک شود؟").setNegativeButton("انصراف",null).setPositiveButton("خروج",(d,b)->{for(int i=0;i<2;i++){web[i].stopLoading();web[i].loadUrl("about:blank");web[i].clearHistory();started[i]=false;failed[i]=false;}CookieManager.getInstance().removeAllCookies(ok->{CookieManager.getInstance().flush();select(-1,null);});WebStorage.getInstance().deleteAllData();}).show();}
    @Override public void onBackPressed(){if(active>=0&&expanded){expanded=false;nav.setVisibility(View.VISIBLE);}else if(active>=0&&!failed[active]&&web[active].canGoBack())web[active].goBack();else if(active>=0)select(-1,null);else super.onBackPressed();}
    @Override protected void onDestroy(){checks.shutdownNow();if(picker!=null){picker.onReceiveValue(null);picker=null;}for(WebView w:web)if(w!=null){((android.view.ViewGroup)w.getParent()).removeView(w);w.destroy();}super.onDestroy();}
}
