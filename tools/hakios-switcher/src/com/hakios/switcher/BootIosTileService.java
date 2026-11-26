package com.hakios.switcher;

import android.app.AlertDialog;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import android.widget.Toast;

public class BootIosTileService extends TileService {
    @Override
    public void onStartListening() {
        super.onStartListening();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(Tile.STATE_INACTIVE);
            t.setLabel("Boot iOS 16.5");
            t.updateTile();
        }
    }

    @Override
    public void onClick() {
        super.onClick();
        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Boot to iOS 16.5?")
            .setMessage("Sync live Android clock and reboot directly into HakiOS iOS 16.5?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Boot iOS", (d, w) -> {
                new Thread(() -> {
                    String err = RootOps.bootToIos(getApplicationContext());
                    if (err != null) {
                        getMainExecutor().execute(() ->
                            Toast.makeText(getApplicationContext(), err, Toast.LENGTH_LONG).show()
                        );
                    }
                }).start();
            })
            .create();
        showDialog(dialog);
    }
}
