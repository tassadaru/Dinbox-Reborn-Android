#!/usr/bin/env python3
"""Changes the decoded Dinbox 5.1 app (apktool folder). Called by build.sh:
patch.py <decoded app> <versionCode> <versionName> <src folder>
Our classes and Media3 are already in smali_classes4 at this point. Every replacement checks how often its text occurs,
so a different Dinbox version stops here instead of being changed halfway."""
import os,sys,re,shutil
A,code,name,SRC=sys.argv[1:5]; S=A+'/smali_classes4'
for d in ('androidx/annotation','androidx/exifinterface','com/google/errorprone','com/google/j2objc'):
    if os.path.isdir(f'{S}/{d}'): shutil.rmtree(f'{S}/{d}')
# our guava must not mix with the app's own
if os.path.isdir(S+'/com/google/common'):
    os.makedirs(S+'/dfxg',exist_ok=True); shutil.copytree(S+'/com/google/common',S+'/dfxg/common',dirs_exist_ok=True); shutil.rmtree(S+'/com/google/common')
n=0
for r,_,fs in os.walk(S):
    for f in fs:
        p=os.path.join(r,f); s=open(p,encoding='utf8').read(); t=s.replace('Lcom/google/common/','Ldfxg/common/')
        if t!=s: open(p,'w',encoding='utf8').write(t); n+=1
print('relocated in',n)
def ed(f,prs):
    p=A+'/'+f; s=open(p,encoding='utf8').read()
    for a,b,c in prs:
        if b in s and a not in s.replace(b,''): continue
        assert s.count(a)==c,(f,a[:70],s.count(a)); s=s.replace(a,b)
    open(p,'w',encoding='utf8').write(s)
L="h.NativeModules.DinboxFix&&h.NativeModules.DinboxFix.link(String(%s||''),%s)"
ed('assets/index.android.bundle',[
 ('e.lastChannelUrl=t.uri,','e.lastChannelUrl=t.uri,'+L%('t.uri','l')+',',1),
 ('n.programUrl=t.uri,','n.programUrl=t.uri,'+L%('t.uri','u')+',',1),
 ("e._videoUrl=new(r(d[10]).VideoUrl)(t),","e._videoUrl=new(r(d[10]).VideoUrl)(t),"+L%('e._videoUrl.uri','u')+",",1),
 ('{style:b.controls.pullRight},o,n)','{style:b.controls.pullRight},o,this.renderControl(h.default.createElement(f.Text,{style:{color:"#fff",fontSize:19,lineHeight:30,width:35,height:30,borderRadius:8,overflow:"hidden",backgroundColor:"rgba(30,30,30,0.9)",textAlign:"center"}},"\\u2699\\ufe0e"),function(){f.NativeModules.DinboxFix&&f.NativeModules.DinboxFix.menu()}),n)',1),
 ("Template:'FuturisticX',logo:o(n[0]),showFavorites:!0,","Template:'FuturisticX',logo:o(n[0]),showFavorites:!0,isAutoPlay:!0,",1),
])
X="h.NativeModules.DinboxFix"
ed('assets/index.android.bundle',[
 # channel lists, categories, favourites (dfx.js)
 ("e.lastErrorCode=parseInt(n.error),e._programCategoryChannelListData=[]","n=__DFX.list(n,t,e,"+X+"),e.lastErrorCode=parseInt(n.error),e._programCategoryChannelListData=[]",1),
 ("e.lastErrorCode=n.error,e._programCategoryListData=[];var s=e;","__DFX.cats(n.categories),e.lastErrorCode=n.error,e._programCategoryListData=[];var s=e;",1),
 ("(i=i.filter(function(e){return 1==e.is_favorited})).length>0","(i=__DFX.order(i.filter(function(e){return 1==e.is_favorited}))).length>0",1),
 ("'favorites'==o.id?e=e.filter(function(e){return 1==e.is_favorited}):","'favorites'==o.id?e=__DFX.order(e.filter(function(e){return 1==e.is_favorited})):",1),
 ("s=this._buildQuery(this.SETTINGS_SAVE_URL,e);fetch(s).then(function(t){return t.json()}).then(function(e){t.lastErrorCode=e.error,'function'==typeof n&&n(t.lastErrorCode)})","s=this._buildQuery(this.SETTINGS_SAVE_URL,e),dfxs=__DFX.saving(e,t,"+X+");fetch(s).then(function(t){return t.json()}).then(function(e){t.lastErrorCode=dfxs?0:e.error,'function'==typeof n&&n(t.lastErrorCode)})",1),
 ("onPress:function(){return n.onChannelPress(t.id,t.has_subscription)},underlayColor:r(d[18]).Styles","onLongPress:function(){__DFX.hold(t,n,M,r(d[18]).Backend,c.NativeModules.DinboxFix)},onPress:function(){return n.onChannelPress(t.id,t.has_subscription)},underlayColor:r(d[18]).Styles",2),
 ("try{s.videos.forEach(function(t,e,o){","try{__DFX.films(s,n,"+X+"),s.videos.forEach(function(t,e,o){",1),
 ("l._videoDetailData=new(r(d[10]).VideoDetail)(e)","l._videoDetailData=new(r(d[10]).VideoDetail)(__DFX.film(e))",1),
 ("o.vid=t,o.is_favorited=e;var u=","o.vid=t,o.is_favorited=e,__DFX.filmSet(t,e,"+X+");var u=",1),
 # the real version on the account page
 ('key:"_makeAppVersion",value:function(){','key:"_makeAppVersion",value:function(){var dfxv=__DFX.version(c.NativeModules.DinboxFix);if(dfxv)return dfxv;',1),
])
# Romanian: a complete table next to the original's languages (src/ro.json), the language chosen by PhoneModule.lang(), the choice in the menu (the provider can hide the settings page)
import json
RO=json.dumps(json.load(open(SRC+'/ro.json',encoding='utf8')),ensure_ascii=True,separators=(',',':'))
ed('assets/index.android.bundle',[
 ("});m.exports={Strings:o}},578,",",ro:"+RO+"});m.exports={Strings:o}},578,",1),
 ("this._interfaceLanguage=this._opts.customLanguageInterface()","this._interfaceLanguage=__DFX.lang(this._opts.customLanguageInterface())",1),
 ("f.default.createElement(y.ScrollView,null,l,s,o,t,n)","f.default.createElement(y.ScrollView,null,l,s,o,t,n,f.default.cloneElement(l,{onPress:function(){__DFX.pickLang(y.NativeModules.DinboxFix)}},f.default.createElement(y.View,{style:h.buttonView},f.default.createElement(y.View,{style:[h.buttonImage,{alignItems:'center',justifyContent:'center'}]},f.default.createElement(y.Text,{style:{color:'#fff',fontSize:26}},__DFX.langCode())),f.default.createElement(c.default,{style:[h.buttonText,{fontSize:r(d[12]).Styles.NavMenuFontSize,textTransform:r(d[12]).Styles.NavMenuTextTransform}]},'Limba / Language: '+__DFX.langName()))))",1),
 ('style:b.error.text},"Video unavailable")','style:b.error.text},__DFX.t("Video unavailable","Video indisponibil"))',1),
 ("defaultValue:'',placeholder:'Password'","defaultValue:'',placeholder:__DFX.t('Password','Cod PIN')",1),
])
p=A+'/assets/index.android.bundle'; s=open(p,encoding='utf8').read()
s=s.replace("Alert.alert('Error',","Alert.alert(__DFX.t('Error','Eroare'),").replace("+'\nError code: '+","+__DFX.t('\nError code: ','\nCod eroare: ')+"); open(p,'w',encoding='utf8').write(s)
# the pause button: the page never heard of it, so the video started again by itself the next time the page was drawn. A pause belongs to its stream.
ed('assets/index.android.bundle',[
 ("resizeMode:'contain',rate:1,paused:!this.state.isPlaying,repeat:!1,playInBackground:!1,playWhenInactive:!1,ignoreSilentSwitch:'ignore',onLoadStart:this.playerOnLoadStart,onLoad:this.playerOnLoad.bind(this),onProgress:this.playerOnProgress.bind(this)","resizeMode:'contain',rate:1,paused:!this.state.isPlaying||!!this._dfxPause&&this._dfxPause===this.state.streamUrl,onPause:function(){e._dfxPause=e.state.streamUrl,e.setState({})},repeat:!1,playInBackground:!1,playWhenInactive:!1,ignoreSilentSwitch:'ignore',onLoadStart:this.playerOnLoadStart,onLoad:this.playerOnLoad.bind(this),onProgress:this.playerOnProgress.bind(this)",1),
 ("onPlay:this.playButtonOnPress.bind(this),onEnterButtonFullscreen","onPlay:function(){e._dfxPause=null,e.playButtonOnPress()},onEnterButtonFullscreen",1),
])
# lists that appear while the screen turns (the programme under the picture after full screen) sometimes never hear their size, or not when the small window closes: they measure themselves
ed('assets/index.android.bundle',[
 ("return o(l,t),l.prototype.scrollTo=function(t,o,n){this._scrollViewRef","return o(l,t),l.prototype.componentDidMount=function(){var t=this,o=function(){try{var o=t._dfxGone||!t._scrollViewRef?null:s.findNodeHandle(t._scrollViewRef);o&&s.UIManager.measure(o,function(o,n,i,l){!t._dfxGone&&i>0&&l>0&&t._onLayout({nativeEvent:{layout:{x:o,y:n,width:i,height:l}}})})}catch(t){}};setTimeout(o,400),this._dfxAgain=setInterval(o,1500)},l.prototype.componentWillUnmount=function(){this._dfxGone=!0,clearInterval(this._dfxAgain)},l.prototype.scrollTo=function(t,o,n){this._scrollViewRef",1),
])
p=A+'/assets/index.android.bundle'; s=open(p,encoding='utf8').read()
if '__DFX=(function' not in s.replace(' ',''): s=open(SRC+'/dfx.js',encoding='utf8').read()+'\n'+s; open(p,'w',encoding='utf8').write(s)
p=A+'/assets/index.android.bundle'; s=open(p,encoding='utf8').read(); n=s.count('StatusBar.setHidden(!0)'); print('status bar spots',n); s=s.replace('StatusBar.setHidden(!0)','StatusBar.setHidden(!1)'); open(p,'w',encoding='utf8').write(s)
# native module
p=A+'/smali/com/brentvatne/react/ReactVideoPackage.smali'; s=open(p).read()
if 'PhoneModule' not in s:
    a='    invoke-static {}, Ljava/util/Collections;->emptyList()Ljava/util/List;\n\n    move-result-object p1\n'
    i=s.index('.method public createNativeModules('); j=s.index(a,i)
    s=s[:j]+'''    new-instance v0, Ldinboxfix/PhoneModule;

    invoke-direct {v0, p1}, Ldinboxfix/PhoneModule;-><init>(Lcom/facebook/react/bridge/ReactApplicationContext;)V

    invoke-static {v0}, Ljava/util/Collections;->singletonList(Ljava/lang/Object;)Ljava/util/List;

    move-result-object p1
'''+s[j+len(a):]
    k=s.index('.locals ',i); e=s.index('\n',k); s=s[:k]+'.locals 1'+s[e:]
    open(p,'w').write(s)
p=A+'/smali/com/futuristic/MainActivity.smali'; s=open(p).read()
if 'PhonePlayer' not in s:
    k=s.index('.method public onConfigurationChanged('); q='invoke-super {p0, p1}, Lcom/facebook/react/ReactActivity;->onConfigurationChanged(Landroid/content/res/Configuration;)V\n'; e=s.index(q,k)+len(q)
    s=s[:e]+'\n    invoke-static {p0}, Ldinboxfix/PhonePlayer;->bars(Landroid/app/Activity;)V\n'+s[e:]
    q='invoke-virtual {p0, v0}, Lcom/futuristic/MainActivity;->sendBroadcast(Landroid/content/Intent;)V'; assert s.count(q)==1; s=s.replace(q,'invoke-static {p0}, Ldinboxfix/PhonePlayer;->turned(Landroid/app/Activity;)V')      # directly, not as a broadcast that gets lost
    s+='''
.method protected onUserLeaveHint()V
    .locals 0

    invoke-super {p0}, Lcom/facebook/react/ReactActivity;->onUserLeaveHint()V

    invoke-static {p0}, Ldinboxfix/PhonePlayer;->leaving(Landroid/app/Activity;)V

    return-void
.end method

.method public onPictureInPictureModeChanged(ZLandroid/content/res/Configuration;)V
    .locals 0

    invoke-super {p0, p1, p2}, Lcom/facebook/react/ReactActivity;->onPictureInPictureModeChanged(ZLandroid/content/res/Configuration;)V

    invoke-static {p0, p1}, Ldinboxfix/PhonePlayer;->pipChanged(Landroid/app/Activity;Z)V

    return-void
.end method
'''; open(p,'w').write(s)
# the small window's size stays unknown to the screens
p=A+'/smali/com/facebook/react/ReactRootView$CustomGlobalLayoutListener.smali'; s=open(p).read()
if 'PhonePlayer' not in s:
    k=s.index('.method private emitUpdateDimensionsEvent()V'); l=s.index('.locals ',k); e=s.index('\n',l); assert int(s[l+8:e])>=1
    s=s[:e]+'\n\n    invoke-static {}, Ldinboxfix/PhonePlayer;->small()Z\n\n    move-result v0\n\n    if-eqz v0, :dfx_big\n\n    return-void\n\n    :dfx_big'+s[e:]
    open(p,'w').write(s)
# manifest: own package (next to the stock app), small window, no advertising / Yandex tracking
p=A+'/AndroidManifest.xml'; s=open(p,encoding='utf8').read()
if 'portal.reborn' not in s:
    s=s.replace('tv.dinboxtv.portal','tv.dinboxtv.portal.reborn')
    s=s.replace('android:name="com.futuristic.MainActivity"','android:name="com.futuristic.MainActivity" android:supportsPictureInPicture="true" android:resizeableActivity="true" android:launchMode="singleTask"')
    for perm in ('com.google.android.gms.permission.AD_ID','android.permission.ACCESS_ADSERVICES_AD_ID','android.permission.ACCESS_ADSERVICES_ATTRIBUTION','android.permission.ACCESS_ADSERVICES_TOPICS','android.permission.READ_EXTERNAL_STORAGE','android.permission.WRITE_EXTERNAL_STORAGE','com.google.android.finsky.permission.BIND_GET_INSTALL_REFERRER_SERVICE'):
        s,c=re.subn(r'\s*<uses-permission android:name="%s"/>'%re.escape(perm),'',s); assert c==1,perm
    s,c=re.subn(r'\s*<service [^>]*com\.yandex\.metrica\.MetricaService".*?</service>','',s,flags=re.S); assert c==1
    s,c=re.subn(r'\s*<provider [^>]*(PreloadInfoContentProvider|MobileAdsInitProvider)"[^>]*/>','',s); assert c==2,c
    s=s.replace('<uses-permission android:name="android.permission.WAKE_LOCK"/>','<uses-permission android:name="android.permission.WAKE_LOCK"/>\n    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES"/>\n    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK"/>',1)
    assert 'android.permission.FOREGROUND_SERVICE"' in s      # sound while the phone is locked
    s=s.replace('</application>','    <service android:name="dinboxfix.PhoneService" android:exported="false" android:foregroundServiceType="mediaPlayback" android:stopWithTask="true"/>\n    </application>',1)
    open(p,'w',encoding='utf8').write(s)
p=A+'/res/values/strings.xml'; s=open(p,encoding='utf8').read()
s=re.sub(r'(<string name="app_name">)[^<]*',r'\1Dinbox Reborn',s); open(p,'w',encoding='utf8').write(s)
p=A+'/apktool.yml'; s=open(p).read()
s=re.sub(r'versionCode: .*','versionCode: '+code,s); s=re.sub(r'versionName: .*','versionName: '+name,s); open(p,'w').write(s)
