package com.shanshui.hidpad;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothProfile;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/*
 * 注意：本工程刻意不使用匿名内部类和 lambda。
 * 旧版 d8(8.2.2) 在 JDK 25 编译产物上处理无名内部类会抛 NPE，
 * 因此所有回调都写成具名静态嵌套类。
 */
public class MainActivity extends Activity {

    static final byte[] MOUSE_DESC = new byte[]{
            0x05, 0x01, 0x09, 0x02, (byte) 0xA1, 0x01, (byte) 0x85, 0x01,
            0x09, 0x01, (byte) 0xA1, 0x00,
            0x05, 0x09, 0x19, 0x01, 0x29, 0x03, 0x15, 0x00, 0x25, 0x01,
            0x75, 0x01, (byte) 0x95, 0x03, (byte) 0x81, 0x02,
            0x75, 0x05, (byte) 0x95, 0x01, (byte) 0x81, 0x03,
            0x05, 0x01, 0x09, 0x30, 0x09, 0x31, 0x09, 0x38,
            0x15, (byte) 0x81, 0x25, 0x7F, 0x75, 0x08, (byte) 0x95, 0x03, (byte) 0x81, 0x06,
            (byte) 0xC0, (byte) 0xC0
    };

    BluetoothAdapter adapter;
    BluetoothHidDevice hid;
    BluetoothDevice target;
    final List<BluetoothDevice> bonded = new ArrayList<BluetoothDevice>();
    int buttons = 0;

    TextView statusDot, statusText, btnConnect;
    LinearLayout connectPanel, deviceList;
    TouchpadView pad;
    final Handler ui = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        getWindow().setStatusBarColor(Color.parseColor("#0B0D12"));

        statusDot = (TextView) findViewById(R.id.statusDot);
        statusText = (TextView) findViewById(R.id.statusText);
        btnConnect = (TextView) findViewById(R.id.btnConnect);
        connectPanel = (LinearLayout) findViewById(R.id.connectPanel);
        deviceList = (LinearLayout) findViewById(R.id.deviceList);
        pad = (TouchpadView) findViewById(R.id.pad);

        adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            setStatus("此设备没有蓝牙", false);
        } else if (!adapter.isEnabled()) {
            setStatus("蓝牙未开启，请先打开", false);
        } else {
            openHid();
        }

        btnConnect.setOnClickListener(new ClickOpenPanel(this));
        findViewById(R.id.btnClose).setOnClickListener(new ClickClosePanel(this));
        findViewById(R.id.btnRefresh).setOnClickListener(new ClickRefresh(this));
        pad.setListener(new PadListener(this));
        bindButton(R.id.btnLeft, 1);
        bindButton(R.id.btnMiddle, 2);
        bindButton(R.id.btnRight, 4);
        requestPerms();
    }

    void bindButton(int id, int bit) {
        TextView v = (TextView) findViewById(id);
        v.setOnTouchListener(new KeyTouch(this, bit));
    }

    void openHid() {
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)) return;
        adapter.getProfileProxy(this, new HidServiceListener(this), BluetoothProfile.HID_DEVICE);
    }

    void onHidServiceReady(BluetoothProfile proxy) {
        hid = (BluetoothHidDevice) proxy;
        BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                "Nebula Pad", "Bluetooth touchpad", "Nebula",
                BluetoothHidDevice.SUBCLASS1_MOUSE, MOUSE_DESC);
        hid.registerApp(sdp, null, null, getMainExecutor(), new HidCallback(this));
    }

    void loadDevices() {
        deviceList.removeAllViews();
        bonded.clear();
        if (adapter == null || !adapter.isEnabled()) {
            addHint("蓝牙未开启");
            return;
        }
        if (!hasPerm()) {
            requestPerms();
            addHint("需要蓝牙权限，已弹出授权框，允许后再刷新");
            return;
        }
        try {
            Set<BluetoothDevice> set = adapter.getBondedDevices();
            if (set != null) bonded.addAll(set);
        } catch (SecurityException e) {
            addHint("没有蓝牙权限");
            return;
        }
        if (bonded.isEmpty()) {
            addHint("没有已配对设备。请先在被控手机上配对一次，再回来刷新。");
            return;
        }
        for (int i = 0; i < bonded.size(); i++) {
            deviceList.addView(deviceRow(bonded.get(i)));
        }
    }

    View deviceRow(BluetoothDevice d) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setBackgroundResource(R.drawable.bg_card);
        row.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        row.setLayoutParams(lp);

        TextView name = new TextView(this);
        name.setText(safeName(d));
        name.setTextColor(Color.parseColor("#E9EBEF"));
        name.setTextSize(15);
        name.getPaint().setFakeBoldText(true);

        TextView mac = new TextView(this);
        mac.setText(d.getAddress());
        mac.setTextColor(Color.parseColor("#898F9C"));
        mac.setTextSize(11);

        row.addView(name);
        row.addView(mac);
        row.setOnClickListener(new ClickDevice(this, d));
        return row;
    }

    void connect(BluetoothDevice d) {
        if (hid == null) {
            toast("HID 服务未就绪，请等两秒或重开蓝牙");
            return;
        }
        try {
            boolean ok = hid.connect(d);
            statusText.setText(ok ? "正在连接 " + safeName(d) + "…" : "连接发起失败");
        } catch (SecurityException e) {
            toast("缺少蓝牙权限");
        }
    }

    void report(int dx, int dy, int wheel) {
        if (hid == null || target == null) return;
        byte[] data = new byte[]{
                (byte) buttons,
                (byte) clamp(dx),
                (byte) clamp(dy),
                (byte) clamp(wheel)
        };
        try {
            hid.sendReport(target, 1, data);
        } catch (Exception ignored) {
        }
    }

    static int clamp(int v) {
        if (v > 127) return 127;
        if (v < -127) return -127;
        return v;
    }

    String safeName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n == null || n.isEmpty() ? d.getAddress() : n;
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    boolean hasPerm() {
        if (Build.VERSION.SDK_INT >= 31) {
            return checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    void requestPerms() {
        if (Build.VERSION.SDK_INT >= 31) {
            requestPermissions(new String[]{
                    Manifest.permission.BLUETOOTH_CONNECT,
                    Manifest.permission.BLUETOOTH_SCAN
            }, 11);
        }
    }

    void addHint(String t) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextColor(Color.parseColor("#898F9C"));
        v.setTextSize(12);
        v.setPadding(dp(4), dp(12), dp(4), dp(12));
        deviceList.addView(v);
    }

    void setStatus(String t, boolean ok) {
        statusText.setText(t);
        statusDot.setBackgroundResource(ok ? R.drawable.dot_ok : R.drawable.dot_warn);
    }

    void toast(String t) {
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show();
    }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ================= 具名回调 =================

    static class ClickOpenPanel implements View.OnClickListener {
        final MainActivity a;
        ClickOpenPanel(MainActivity a) { this.a = a; }
        public void onClick(View v) {
            a.connectPanel.setVisibility(View.VISIBLE);
            a.loadDevices();
        }
    }

    static class ClickClosePanel implements View.OnClickListener {
        final MainActivity a;
        ClickClosePanel(MainActivity a) { this.a = a; }
        public void onClick(View v) { a.connectPanel.setVisibility(View.GONE); }
    }

    static class ClickRefresh implements View.OnClickListener {
        final MainActivity a;
        ClickRefresh(MainActivity a) { this.a = a; }
        public void onClick(View v) { a.loadDevices(); }
    }

    static class ClickDevice implements View.OnClickListener {
        final MainActivity a;
        final BluetoothDevice d;
        ClickDevice(MainActivity a, BluetoothDevice d) { this.a = a; this.d = d; }
        public void onClick(View v) { a.connect(d); }
    }

    static class PadListener implements TouchpadView.Listener {
        final MainActivity a;
        PadListener(MainActivity a) { this.a = a; }
        public void onMove(int dx, int dy) { a.report(dx, dy, 0); }
        public void onScroll(int amount) { a.report(0, 0, amount); }
    }

    static class KeyTouch implements View.OnTouchListener {
        final MainActivity a;
        final int bit;
        KeyTouch(MainActivity a, int bit) { this.a = a; this.bit = bit; }
        public boolean onTouch(View view, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    a.buttons |= bit;
                    a.report(0, 0, 0);
                    view.setAlpha(0.55f);
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    a.buttons &= ~bit;
                    a.report(0, 0, 0);
                    view.setAlpha(1f);
                    break;
            }
            return true;
        }
    }

    static class HidServiceListener implements BluetoothProfile.ServiceListener {
        final MainActivity a;
        HidServiceListener(MainActivity a) { this.a = a; }
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            if (profile == BluetoothProfile.HID_DEVICE) a.onHidServiceReady(proxy);
        }
        public void onServiceDisconnected(int profile) {
            a.hid = null;
            a.ui.post(new RunStatus(a, "蓝牙服务断开", false));
        }
    }

    static class HidCallback extends BluetoothHidDevice.Callback {
        final MainActivity a;
        HidCallback(MainActivity a) { this.a = a; }

        public void onAppStatusChanged(BluetoothDevice plugged, boolean registered) {
            a.ui.post(new RunStatus(a, registered ? "已就绪，点连接选设备" : "注册失败", registered));
        }

        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                a.target = device;
                a.ui.post(new RunConnected(a, device));
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                if (a.target != null && a.target.equals(device)) {
                    a.target = null;
                    a.ui.post(new RunStatus(a, "已断开", false));
                }
            }
        }
    }

    static class RunStatus implements Runnable {
        final MainActivity a;
        final String msg;
        final boolean ok;
        RunStatus(MainActivity a, String msg, boolean ok) { this.a = a; this.msg = msg; this.ok = ok; }
        public void run() { a.setStatus(msg, ok); }
    }

    static class RunConnected implements Runnable {
        final MainActivity a;
        final BluetoothDevice d;
        RunConnected(MainActivity a, BluetoothDevice d) { this.a = a; this.d = d; }
        public void run() {
            String n = a.safeName(d);
            a.setStatus("已连接 " + n + " · 可触控", true);
            a.connectPanel.setVisibility(View.GONE);
            a.toast("已连接 " + n);
        }
    }
}
