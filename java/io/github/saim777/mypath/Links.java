package io.github.saim777.mypath;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.res.AssetManager;
import android.content.res.XmlResourceParser;
import java.io.IOException;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

/** Reads from an installed app which web links and own links it opens. */
final class Links {
    static String read(Context c, String app) {
        JSONObject out = new JSONObject();
        try {
            PackageInfo info = c.getPackageManager().getPackageInfo(app, 0);
            out.put("version", info.versionName);
            JSONArray list = new JSONArray();
            out.put("links", list);
            Context other = c.createPackageContext(app, 0);
            AssetManager files = other.getAssets();
            for (int k = 1; k < 24; k++) {
                try (XmlResourceParser x = files.openXmlResourceParser(k, "AndroidManifest.xml")) { filters(x, other, app, list); }
                catch (IOException e) { /* no description under this number */ }
            }
        } catch (Exception e) {
            try { out.put("error", String.valueOf(e)); } catch (JSONException e2) { /* cannot happen */ }
        }
        return out.toString();
    }

    private static void filters(XmlResourceParser x, Context other, String app, JSONArray list) throws Exception {
        String screen = "";
        JSONObject f = null;
        for (int t = x.next(); t != XmlPullParser.END_DOCUMENT; t = x.next()) {
            String tag = x.getName();
            if (t == XmlPullParser.START_TAG) {
                if ("manifest".equals(tag)) { if (!app.equals(x.getAttributeValue(null, "package"))) return; }
                else if ("activity".equals(tag) || "activity-alias".equals(tag)) screen = value(x, other, android.R.attr.name);
                else if ("intent-filter".equals(tag)) f = new JSONObject().put("screen", screen).put("view", false).put("open", false).put("data", new JSONArray());
                else if (f != null && "action".equals(tag)) { if ("android.intent.action.VIEW".equals(value(x, other, android.R.attr.name))) f.put("view", true); }
                else if (f != null && "category".equals(tag)) { if ("android.intent.category.BROWSABLE".equals(value(x, other, android.R.attr.name))) f.put("open", true); }
                else if (f != null && "data".equals(tag)) {
                    JSONObject d = new JSONObject();
                    put(d, "scheme", value(x, other, android.R.attr.scheme));
                    put(d, "host", value(x, other, android.R.attr.host));
                    put(d, "path", value(x, other, android.R.attr.path));
                    put(d, "prefix", value(x, other, android.R.attr.pathPrefix));
                    put(d, "pattern", value(x, other, android.R.attr.pathPattern));
                    f.getJSONArray("data").put(d);
                }
            } else if (t == XmlPullParser.END_TAG && "intent-filter".equals(tag) && f != null) {
                if (f.getBoolean("view")) { f.remove("view"); list.put(f); }
                f = null;
            }
        }
    }

    private static void put(JSONObject d, String k, String v) throws JSONException { if (!v.isEmpty()) d.put(k, v); }

    /* Looks an attribute up by its number, because some apps are built without attribute names. */
    private static String value(XmlResourceParser x, Context other, int id) {
        for (int i = 0; i < x.getAttributeCount(); i++) {
            if (x.getAttributeNameResource(i) != id) continue;
            int ref = x.getAttributeResourceValue(i, 0);
            if (ref != 0) try { return other.getResources().getString(ref); } catch (RuntimeException e) { return "@" + ref; }
            String v = x.getAttributeValue(i);
            return v == null ? "" : v;
        }
        return "";
    }

    private Links() { }
}
