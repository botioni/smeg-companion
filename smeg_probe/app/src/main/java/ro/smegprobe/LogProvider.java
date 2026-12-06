package ro.smegprobe;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Furnizeaza fisierul de jurnal catre alte aplicatii (share) fara FileUriExposedException. */
public class LogProvider extends ContentProvider {
    static final String AUTHORITY = "ro.smegprobe.logs";
    static final Uri CURRENT = Uri.parse("content://" + AUTHORITY + "/current");

    @Override public boolean onCreate() { return true; }

    private File currentFile() {
        SharedPreferences p = getContext().getSharedPreferences("smeg", 0);
        String path = p.getString("log_path", null);
        if (path == null || path.isEmpty()) return null;
        File f = new File(path);
        return f.exists() ? f : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = currentFile();
        if (f == null) throw new FileNotFoundException("jurnal lipsa");
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = currentFile();
        String[] cols = projection != null ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i]))
                row[i] = f == null ? "smeg.log" : f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i]))
                row[i] = f == null ? 0L : f.length();
            else
                row[i] = null;
        }
        c.addRow(row);
        return c;
    }

    @Override public String getType(Uri uri) { return "text/plain"; }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }

    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }

    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
