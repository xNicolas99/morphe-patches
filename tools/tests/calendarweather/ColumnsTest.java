package org.ungoogled.honorcalendar;

import android.database.CharArrayBuffer;
import android.database.MatrixCursor;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35}, manifest = Config.NONE)
public class ColumnsTest {
    @Test public void textIsCopiedFromTheRightColumn() {
        MatrixCursor inner = new MatrixCursor(new String[] {"_id", "title"});
        inner.addRow(new Object[] {1, "meeting"});
        Columns columns = new Columns(inner, new String[] {"title", "absent"});
        columns.moveToFirst();
        CharArrayBuffer buffer = new CharArrayBuffer(16);
        columns.copyStringToBuffer(0, buffer);
        assertEquals("meeting", new String(buffer.data, 0, buffer.sizeCopied));
        columns.copyStringToBuffer(1, buffer);
        assertEquals(0, buffer.sizeCopied);
        columns.close();
    }
}
