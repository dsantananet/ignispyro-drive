package pt.ignispyro.drive;

interface UpdateHost {
    boolean foregroundForUpdates();
    boolean safeForUpdateDialog();
    void updateIndication(boolean available);
    void updateMessage(String message);
}
