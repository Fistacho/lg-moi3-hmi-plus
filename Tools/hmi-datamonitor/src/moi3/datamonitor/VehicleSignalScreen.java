package moi3.datamonitor;

import de.vw.mib.event.HMIEvent;
import de.vw.mib.event.TouchEvent;
import de.vw.mib.graphics.Color;
import de.vw.mib.graphics.Graphics3D;
import de.vw.mib.graphics.Rectangle;
import de.vw.mib.widgets.Container;
import de.vw.mib.widgets.TextArea;
import de.vw.mib.widgets.controller.AbstractWidgetController;
import de.vw.mib.widgets.models.ViewModel;
import de.vw.mib.widgets.models.WidgetModel;
import de.vw.mib.widgets.params.ContainerParams;
import java.util.ArrayList;
import java.util.List;

/** Diagnostic view hosted inside the existing Car Performance app. */
public final class VehicleSignalScreen extends Container {
    private static final int ROWS = 10, ROW_Y = 106, ROW_HEIGHT = 35;
    private final VehicleSignalProbe probe = new VehicleSignalProbe();
    private final TextArea[][] cells = new TextArea[ROWS][8];
    private final TextArea detail, status, paging;
    private final int width;
    private List<VehicleSignalProbe.Reading> readings;
    private int page, selected;
    private volatile long painted = -1;
    private long lastRefresh = -1;

    public VehicleSignalScreen(int width, int height, Runnable close) {
        this.width = width;
        ContainerParams params = new ContainerParams();
        params.width = width;
        params.height = height;
        params.layoutable = false;
        init(params, "VehicleSignalTest_Screen", 0);
        setUI(new MonitorScreen.UI() {
            @Override public void paint(Graphics3D graphics, ViewModel view, WidgetModel widget, Rectangle clip,
                                        Rectangle bounds, boolean debug, float alpha, int effect) {
                if (alpha > 0 && clip.width > 0 && clip.height > 0) painted = VehicleSources.now();
                super.paint(graphics, view, widget, clip, bounds, debug, alpha, effect);
            }
        });
        List<WidgetModel> children = new ArrayList<>();
        boolean vehicle = Boolean.getBoolean("moi3.oncar");
        children.add(text("Heading", vehicle ? "Vehicle signal test" : "Vehicle signal test | Simulator", 20, 10, width - 630, 42, 28));
        children.add(text("Close", "[ Back to gauges ]", width - 200, 10, 190, 42, 22));
        paging = text("Page", "", width - 454, 10, 92, 42, 21);
        children.add(paging);
        children.add(text("Previous", "[ Previous ]", width - 596, 10, 135, 42, 21));
        children.add(text("Next", "[ Next ]", width - 350, 10, 125, 42, 21));
        String[] names = {"SIGNAL", "SOURCE", "RAW VALUE", "UNIT", "STATE", "RECEIPTS", "CHANGES", "AGE"};
        int[] x = {20, 541, 646, 783, 872, 1051, 1158, 1268};
        int[] w = {515, 100, 130, 84, 170, 100, 105, 95};
        for (int column = 0; column < names.length; column++) {
            children.add(text("Column" + column, names[column], x[column], 78, w[column], 28, 18));
            for (int row = 0; row < ROWS; row++) {
                TextArea cell = text("Row" + row + "_" + column, "", x[column], ROW_Y + ROW_HEIGHT * row,
                    w[column], ROW_HEIGHT - 2, column == 0 ? 20 : 18);
                cells[row][column] = cell;
                children.add(cell);
            }
        }
        status = text("Status", "", 20, 47, width - 40, 28, 18);
        detail = text("Detail", "", 20, 468, width - 40, 30, 17);
        children.add(status);
        children.add(detail);
        children.add(text("HistoryLegend", "+ Valid value seen     ~ Raw value changed     ? Unparsed value seen",
            20, 498, width - 40, 25, 17));
        setChildren(children.toArray(new WidgetModel[0]));
        setController(new AbstractWidgetController() {
            public boolean consumeHMIEvent(HMIEvent event, String name) { return false; }
            public boolean consumeTouchEvent(TouchEvent event) {
                int x = event.getX() - getAbsX();
                int y = event.getY() - getAbsY();
                if (!TouchBounds.contains(x, y, 0, 0, width, height)) return false;
                if (event.getType() == TouchEvent.CLICK) {
                    if (x >= width - 200 && y < 58) close.run();
                    else if (y < 52 && x >= width - 596 && x < width - 225) {
                        if (x < width - 461) move(-1);
                        else if (x >= width - 350) move(1);
                    } else if (y >= ROW_Y && y < ROW_Y + ROWS * ROW_HEIGHT) {
                        selected = Math.min(readings.size() - 1, page * ROWS + (y - ROW_Y) / ROW_HEIGHT);
                        showReadings();
                    }
                }
                return true;
            }
        });
        readings = probe.readings(VehicleSources.now());
        showReadings();
        set_visible(false);
    }

    public void open() {
        set_visible(true);
        refresh();
    }

    public void close() {
        set_visible(false);
        painted = lastRefresh = -1;
        selected = page = 0;
        probe.reconcile(false, VehicleSources.now());
    }

    public void refresh() {
        long now = VehicleSources.now();
        if (lastRefresh >= 0 && now - lastRefresh < 250) return;
        lastRefresh = now;
        probe.reconcile(rendered(), now);
        readings = probe.readings(now);
        page = Math.min(page, pages() - 1);
        selected = readings.isEmpty() ? -1 : Math.max(page * ROWS, Math.min(selected, readings.size() - 1));
        showReadings();
        repaint();
    }

    public boolean rendered() {
        return is_visible() && getAbsAlpha() > 0 && painted >= 0 && VehicleSources.now() - painted < 2000;
    }

    public int pageNumber() { return page + 1; }
    public String sourceStatus() { return probe.status(); }
    public String[] demand() { return rendered() ? probe.demand() : new String[0]; }

    private int pages() { return Math.max(1, (readings.size() + ROWS - 1) / ROWS); }

    private void move(int direction) {
        int next = page + direction;
        if (next < 0 || next >= pages()) return;
        page = next;
        selected = page * ROWS;
        showReadings();
    }

    private void showReadings() {
        for (int row = 0; row < ROWS; row++) {
            int index = page * ROWS + row;
            VehicleSignalProbe.Reading reading = index < readings.size() ? readings.get(index) : null;
            String[] values = reading == null ? new String[]{"", "", "", "", "", "", "", ""}
                : new String[]{reading.name, reading.source, reading.value, reading.unit, reading.state,
                    reading.history.isEmpty() ? Long.toString(reading.samples) : reading.history + " " + reading.samples,
                    reading.changes < 0 ? "--" : Long.toString(reading.changes), reading.age};
            for (int column = 0; column < values.length; column++) cells[row][column].set_text(values[column]);
            cells[row][4].set_colorForeground(reading == null ? Color.WHITE : stateColor(reading.state));
            cells[row][5].set_colorForeground(reading == null || reading.history.isEmpty() ? Color.WHITE
                : "+".equals(reading.history) ? Color.GREEN : Color.YELLOW);
            cells[row][0].set_colorForeground(reading != null && index == selected ? Color.ORANGE : Color.WHITE);
        }
        if (readings.isEmpty()) {
            detail.set_text("No signals configured");
        } else {
            VehicleSignalProbe.Reading current = readings.get(selected);
            detail.set_text(current.name + " | " + current.detail);
        }
        status.set_text(probe.status());
        paging.set_text(pageNumber() + " / " + pages());
    }

    private static Color stateColor(String state) {
        if ("Received".equals(state)) return Color.GREEN;
        if ("Invalid".equals(state) || "Stale".equals(state) || "Unparsed".equals(state)) return Color.ORANGE;
        return Color.YELLOW;
    }

    private static TextArea text(String name, String value, int x, int y, int w, int h, int size) {
        return MonitorScreen.text("SignalTest_" + name, value, x, y, w, h, size);
    }
}
