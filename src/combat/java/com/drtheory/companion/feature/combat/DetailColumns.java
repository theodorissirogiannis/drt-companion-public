package com.drtheory.companion.feature.combat;

import com.drtheory.companion.api.v0.ui.UiNode;
import com.drtheory.companion.ui.CoreTokens;
import com.drtheory.companion.ui.SharedTable;
import com.drtheory.companion.ui.SharedTable.Align;
import com.drtheory.companion.ui.SharedTable.Column;
import com.drtheory.companion.ui.SharedTable.Row;
import com.drtheory.companion.ui.SharedTable.Width;
import java.util.ArrayList;
import java.util.List;

/** Maps a record's detail rows, which have different numbers of values, into one table. */
record DetailColumns(List<Column> columns, List<Row> rows) {

    private static final int ROW_HEIGHT = 10;
    private static final int VALUE_WIDTH = 100;
    private static final int LAST_WIDTH = 140; // Timestamps share the rightmost column.
    private static final SharedTable.Style STYLE =
            new SharedTable.Style(CoreTokens.VALUE, CoreTokens.VALUE, CoreTokens.VALUE, CoreTokens.FAINT);

    static DetailColumns from(List<String[]> lines) {
        int count = 1;
        for (String[] line : lines) count = Math.max(count, line.length);

        List<Column> columns = new ArrayList<>(count);
        columns.add(new Column(lines.getFirst()[0], Align.LEFT, Width.FLEX, 1, false));
        for (int i = 1; i < count; i++)
            columns.add(new Column("", Align.RIGHT, Width.CONTENT, i == count - 1 ? LAST_WIDTH : VALUE_WIDTH, true));

        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < lines.size(); i++) {
            String[] line = lines.get(i);
            if (line.length == 1) {
                rows.add(Row.section(line[0]));
                continue;
            }

            List<String> cells = new ArrayList<>(count);
            cells.add(line[0]);
            for (int j = line.length; j < count; j++) cells.add("");
            for (int j = 1; j < line.length; j++) cells.add(line[j] == null ? "" : line[j]);
            rows.add(new Row(false, cells));
        }
        return new DetailColumns(List.copyOf(columns), List.copyOf(rows));
    }

    UiNode node(String key) {
        return new SharedTable(columns, rows, ROW_HEIGHT, STYLE).node(key);
    }
}
