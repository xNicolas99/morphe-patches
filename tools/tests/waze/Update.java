package org.ungoogled.waze;

import java.util.ArrayList;
import java.util.List;

/** Stands in for Waze's NativeAlertRepositoryUpdate: the getters Bridge reads by name. */
public final class Update {
    private final List<Update> list = new ArrayList<>();
    private int lat, lng;
    private String id = "";

    public static Update of(String... ids) {
        Update out = new Update();
        for (String id : ids) {
            Update alert = new Update();
            alert.id = id;
            alert.lat = 1_000_000 + id.hashCode() % 1000;
            alert.lng = 2_000_000;
            out.list.add(alert);
        }
        return out;
    }

    public List<Update> getDescriptorsList() { return list; }
    public Update getInfo() { return this; }
    public Update getPosition() { return this; }
    public Update getAlertId() { return this; }
    public int getLatitude() { return lat; }
    public int getLongitude() { return lng; }
    public int getTypeValue() { return 1; }
    public int getSubType() { return 0; }
    public int getTriggerDistanceMeters() { return 500; }
    public int getNumThumbsUp() { return 0; }
    public int getReportId() { return 0; }
    public String getUniqueId() { return id; }
    public String getUuid() { return ""; }
    public String getTitle() { return "Test alert"; }
    public String getDescription() { return ""; }
    public String getIconName() { return ""; }
}
