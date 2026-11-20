package com.fruitvending.model;

public class LaserReading {
    private boolean laserBlocked;
    private String checkedAt;

    public LaserReading() {
    }

    public LaserReading(boolean laserBlocked, String checkedAt) {
        this.laserBlocked = laserBlocked;
        this.checkedAt = checkedAt;
    }

    public boolean isLaserBlocked() {
        return laserBlocked;
    }

    public void setLaserBlocked(boolean laserBlocked) {
        this.laserBlocked = laserBlocked;
    }

    public String getCheckedAt() {
        return checkedAt;
    }

    public void setCheckedAt(String checkedAt) {
        this.checkedAt = checkedAt;
    }
}
