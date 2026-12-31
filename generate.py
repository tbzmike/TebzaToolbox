import json,subprocess,html
tools=json.loads(subprocess.check_output(['node','-e',"console.log(JSON.stringify(require('./assets/tools').tools.map(t=>[t.id,t.name])))"]))
p='za.co.tebza.toolbox'
assert len(set(i for i,n in tools))==len(tools)
perms="INTERNET REQUEST_INSTALL_PACKAGES RECEIVE_BOOT_COMPLETED POST_NOTIFICATIONS ACCESS_NETWORK_STATE ACCESS_WIFI_STATE ACCESS_COARSE_LOCATION ACCESS_FINE_LOCATION MODIFY_AUDIO_SETTINGS RECORD_AUDIO TRANSMIT_IR ACTIVITY_RECOGNITION BODY_SENSORS FOREGROUND_SERVICE FOREGROUND_SERVICE_MEDIA_PROJECTION BLUETOOTH BLUETOOTH_CONNECT".split()
permissions="".join('<uses-permission android:name="android.permission.%s"/>'%x for x in perms)
m=f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{p}" android:versionCode="16" android:versionName="0.2.14">
<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/>
{permissions}
<queries><package android:name="com.whatsapp"/><package android:name="com.whatsapp.w4b"/><intent><action android:name="android.intent.action.TTS_SERVICE"/></intent></queries>
<uses-feature android:name="android.hardware.microphone" android:required="false"/><uses-feature android:name="android.hardware.location" android:required="false"/><uses-feature android:name="android.hardware.bluetooth" android:required="false"/><uses-feature android:name="android.hardware.consumerir" android:required="false"/>
<uses-permission android:name="android.permission.CAMERA"/>
<uses-feature android:name="android.hardware.camera" android:required="false"/>
<uses-feature android:name="android.hardware.camera.autofocus" android:required="false"/>
<application android:allowBackup="false" android:icon="@drawable/icon" android:label="Tebza Toolbox" android:theme="@android:style/Theme.Material.NoActionBar" android:resizeableActivity="true">
<service android:name=".UpdateWatch" android:permission="android.permission.BIND_JOB_SERVICE" android:exported="true"/>
<service android:name=".UpdateDownload" android:permission="android.permission.BIND_JOB_SERVICE" android:exported="true"/><receiver android:name=".UpdateAction" android:exported="false"/><provider android:name=".UpdateApkProvider" android:authorities="{p}.updateapk" android:exported="false" android:grantUriPermissions="true"/><activity android:name=".UpdatesActivity" android:exported="false"/>
<service android:name=".Capture" android:foregroundServiceType="mediaProjection" android:exported="false"/>
<service android:name=".SmartSelectService" android:label="@string/smart_select_service" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE" android:exported="true"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter><meta-data android:name="android.accessibilityservice" android:resource="@xml/smart_select_accessibility"/></service>
<service android:name=".SmartSelectProjection" android:foregroundServiceType="mediaProjection" android:exported="false"/>
<provider android:name=".SmartSelectProvider" android:authorities="{p}.smartselect" android:exported="false" android:grantUriPermissions="true"/>
<activity android:name=".SmartSelectActivity" android:theme="@style/SmartSelectTheme" android:exported="true" android:excludeFromRecents="true" android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize|uiMode" android:taskAffinity="{p}.smartselect" android:launchMode="singleTask">
<intent-filter><action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/><category android:name="android.intent.category.BROWSABLE"/><data android:scheme="tebzatools" android:host="open" android:path="/select_text_on_screen"/></intent-filter>
</activity>
<activity android:name=".WhatsAppCleanerActivity" android:exported="true" android:label="WhatsApp storage cleaner" android:configChanges="orientation|screenSize|keyboardHidden|smallestScreenSize" android:resizeableActivity="true">
<intent-filter><action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/><category android:name="android.intent.category.BROWSABLE"/><data android:scheme="tebzatools" android:host="open" android:path="/whatsapp_storage_cleaner"/></intent-filter>
</activity>
<activity android:name=".Main" android:windowSoftInputMode="adjustResize" android:exported="true" android:configChanges="uiMode|orientation|screenSize|keyboardHidden|smallestScreenSize">
<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>
<intent-filter><action android:name="android.intent.action.VIEW"/><category android:name="android.intent.category.DEFAULT"/><category android:name="android.intent.category.BROWSABLE"/><data android:scheme="tebzatools" android:host="open"/></intent-filter>
<intent-filter><action android:name="android.intent.action.SEND"/><action android:name="android.intent.action.SEND_MULTIPLE"/><category android:name="android.intent.category.DEFAULT"/><data android:mimeType="*/*"/></intent-filter>
<meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/>
</activity>'''
s='<shortcuts xmlns:android="http://schemas.android.com/apk/res/android">'
v='<resources><string name="smart_select_service">Toolbox Smart Select (optional)</string><string name="smart_select_description">Capture one screen only when you open Smart Select. Choose a region, then process it on your device. No background monitoring, password collection or uploads.</string></resources>'.replace('</resources>','')
# Keep the existing four shortcut IDs first for Android launchers with a short menu.
first=['compass','spirit_level','flashlight','ruler']
for i,n in sorted(tools,key=lambda item:first.index(item[0]) if item[0] in first else len(first)):
 assert __import__('pathlib').Path('res/drawable-nodpi/tool_'+i+'.png').is_file()
 target='SmartSelectActivity' if i=='select_text_on_screen' else 'WhatsAppCleanerActivity' if i=='whatsapp_storage_cleaner' else 'Main'
 m+=f'''<activity-alias android:name=".tool.{i}" android:targetActivity=".{target}" android:icon="@drawable/tool_{i}" android:label="{html.escape(n)}" android:enabled="false" android:exported="true"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter></activity-alias>\n'''
 v+=f'<string name="tool_{i}">{html.escape(n)}</string>'
 s+=f'<shortcut android:shortcutId="{i}" android:enabled="true" android:shortcutShortLabel="@string/tool_{i}" android:shortcutLongLabel="@string/tool_{i}" android:icon="@drawable/tool_{i}"><intent android:action="android.intent.action.VIEW" android:targetPackage="{p}" android:targetClass="{p}.{target}" android:data="tebzatools://open/{i}"/></shortcut>'
open('AndroidManifest.xml','w').write(m+'</application></manifest>')
open('res/xml/shortcuts.xml','w').write(s+'</shortcuts>')
open('res/values/strings.xml','w').write(v+'</resources>')
open('tools.tsv','w').writelines(f'{n}\ttebzatools://open/{i}\n' for i,n in tools)
