package io.github.saim777.mypath;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/** A place where the camera app can put one photo for this app. Nobody else can read it. */
public class Shots extends ContentProvider {
    static final String AT = "io.github.saim777.mypath.shots";

    static Uri fresh(Context c) {
        File[] old = dir(c).listFiles();
        if (old != null) for (File f : old) if (System.currentTimeMillis() - f.lastModified() > 6 * 3600000L) f.delete();
        return Uri.parse("content://" + AT + "/" + System.currentTimeMillis() + ".jpg");
    }

    private static File dir(Context c) {
        File d = new File(c.getCacheDir(), "shots");
        d.mkdirs();
        return d;
    }

    static File file(Context c, Uri u) {
        String n = u.getLastPathSegment();
        if (n == null || !n.matches("\\d{1,16}\\.jpg")) throw new SecurityException("not a photo");
        return new File(dir(c), n);
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return "image/jpeg"; }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(file(getContext(), u), ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public Cursor query(Uri u, String[] cols, String where, String[] args, String order) {
        if (cols == null) cols = new String[] { OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE };
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        File f = file(getContext(), u);
        for (int i = 0; i < cols.length; i++) row[i] = OpenableColumns.DISPLAY_NAME.equals(cols[i]) ? f.getName() : OpenableColumns.SIZE.equals(cols[i]) ? (Object) f.length() : null;
        c.addRow(row);
        return c;
    }

    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String w, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String w, String[] a) { throw new UnsupportedOperationException(); }
}
