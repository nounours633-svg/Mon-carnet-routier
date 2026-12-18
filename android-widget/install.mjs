import fs from "node:fs";
import path from "node:path";

const root = process.cwd();
const source = path.join(root, "android-widget", "src", "main");
const target = path.join(root, "app", "src", "main");
const manifestPath = path.join(target, "AndroidManifest.xml");

if (!fs.existsSync(manifestPath)) {
  throw new Error("Bubblewrap did not generate app/src/main/AndroidManifest.xml. Stop without building.");
}
if (!fs.existsSync(source)) {
  throw new Error("Android widget source folder is missing.");
}

fs.cpSync(source, target, { recursive: true });

let manifest = fs.readFileSync(manifestPath, "utf8");
const marker = "<!-- MON_CARNET_ROUTIER_WIDGET_NATIVE -->";
if (!manifest.includes(marker)) {
  const block = `
        ${marker}
        <activity
            android:name="fr.nounours79.moncarnetroutier.widget.WidgetEditActivity"
            android:exported="false"
            android:theme="@android:style/Theme.Material.NoActionBar">
        </activity>
        <activity
            android:name="fr.nounours79.moncarnetroutier.widget.WidgetPairingActivity"
            android:exported="true"
            android:excludeFromRecents="true"
            android:theme="@android:style/Theme.Material.Light.NoActionBar">
            <intent-filter>
                <action android:name="android.intent.action.VIEW" />
                <category android:name="android.intent.category.DEFAULT" />
                <category android:name="android.intent.category.BROWSABLE" />
                <data android:scheme="moncarnetroutier" android:host="widget-pair" />
            </intent-filter>
        </activity>
        <receiver
            android:name="fr.nounours79.moncarnetroutier.widget.CarnetWidgetProvider"
            android:exported="true">
            <intent-filter>
                <action android:name="android.appwidget.action.APPWIDGET_UPDATE" />
                <action android:name="fr.nounours79.moncarnetroutier.widget.REFRESH" />
                <action android:name="fr.nounours79.moncarnetroutier.widget.EDIT" />
            </intent-filter>
            <meta-data
                android:name="android.appwidget.provider"
                android:resource="@xml/carnet_widget_info" />
        </receiver>
        <!-- /MON_CARNET_ROUTIER_WIDGET_NATIVE -->`;
  if (!manifest.includes("</application>")) {
    throw new Error("Cannot locate application closing tag in generated AndroidManifest.xml.");
  }
  manifest = manifest.replace("</application>", block + "\n    </application>");
  fs.writeFileSync(manifestPath, manifest, "utf8");
}

console.log("Native widget files copied and Android manifest patched.");
