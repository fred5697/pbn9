package com.pbn.ct9.ui.memberCenter;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothGatt;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Bundle;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.databinding.DataBindingUtil;
import androidx.databinding.ObservableField;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.clj.fastble.BleManager;
import com.clj.fastble.callback.BleGattCallback;
import com.clj.fastble.callback.BleScanCallback;
import com.clj.fastble.data.BleDevice;
import com.clj.fastble.exception.BleException;
import com.clj.fastble.scan.BleScanRuleConfig;
import com.pbn.ct9.R;
import com.pbn.ct9.bean.BluetoothBean;
import com.pbn.ct9.ble.IBluetoothManager;
import com.pbn.ct9.databinding.ActivityBleDeviceSearchBinding;
import com.pbn.ct9.ui.adapter.BluetoothInfoAdapter;
import com.pbn.ct9.utils.Constant;
import com.pbn.ct9.utils.WaitDialogUtil;
import com.pbn.ct9.utils.WindowInsetHelper;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.json.JSONException;
import org.json.JSONObject;

public class BleDeviceSearch extends AppCompatActivity
{
	private static final String TAG = BleDeviceSearch.class.getSimpleName();
	private static final long NOTIFY_READY_TIMEOUT_MS = 4000L;
	private static final long NOTIFY_READY_POLL_INTERVAL_MS = 200L;
	private ActivityBleDeviceSearchBinding binding;
	private final ObservableField<String> mMsg = new ObservableField<>("beforeInit");
    private static final long SCAN_TIMEOUT_MS = 2500L;
	private boolean isScanStarted = false;
    private final Handler uiHandler = new Handler();

	private BluetoothInfoAdapter bluetoothInfoAdapter;
	private final List<BluetoothBean> bluetoothBeanList = new ArrayList<>();
	private final ExecutorService networkExecutor = Executors.newSingleThreadExecutor();
	//public String sn="CM2012819";
	public String sn="CM";
	//public String sn="CM42570002";
	public String ss0="";
	public String ssn="";
	private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
			new ActivityResultContracts.RequestMultiplePermissions(), result -> {
				if(hasAllRequiredPermissions()) {
					startSearchWithBluetoothCheck();
				}
				else {
					Toast.makeText(this, "Bluetooth permissions are required to search devices.", Toast.LENGTH_LONG).show();
				}
			});
	private final ActivityResultLauncher<Intent> enableBluetoothLauncher = registerForActivityResult(
			new ActivityResultContracts.StartActivityForResult(), result -> {
				if(isBluetoothEnabled()) {
					search();
				}
				else {
					Toast.makeText(this, "Please enable Bluetooth to continue.", Toast.LENGTH_SHORT).show();
				}
			});


	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		binding = DataBindingUtil.setContentView(this, R.layout.activity_ble_device_search);
		WindowInsetHelper.enableEdgeToEdge(this);
		WindowInsetHelper.applySystemBarPadding(binding.getRoot(), true, true, true, true);
		binding.setActivityMsg(mMsg); //綁定 Layout 上 Data 的成員
//		binding.setActivity(this);

		binding.getActivityMsg().set("onCreate");
		initBluetoothInfoAdapter();
		BleManager.getInstance().initScanRule(new BleScanRuleConfig.Builder()
				.setScanTimeOut(SCAN_TIMEOUT_MS)
				.build());

		acceptPermissions();
		mMsg.set("BluetoothSearch");
	}

	@Override protected void onDestroy() {
		super.onDestroy();
		safeCancelScan();
		networkExecutor.shutdownNow();
	}

	/**
	 * 搜尋藍芽設備。找到後新增到 List
	 */
	@SuppressLint("MissingPermission")
	public void search() {
		if(!hasAllRequiredPermissions()) {
			acceptPermissions();
			return;
		}
		if(!isBluetoothEnabled()) {
			startSearchWithBluetoothCheck();
			return;
		}

		bluetoothBeanList.clear();
		bluetoothInfoAdapter.setNewInstance(new ArrayList<>());
		safeCancelScan();
		isScanStarted = false;
		WaitDialogUtil.show(BleDeviceSearch.this, getString(R.string.search_device));
		WaitDialogUtil.dismiss(3000);
		BleManager.getInstance().scan(new BleScanCallback()
		{
			@Override
			public void onScanStarted(boolean success) {
				isScanStarted = success;
				if(!success) {
					WaitDialogUtil.dismiss();
					Toast.makeText(BleDeviceSearch.this, "Bluetooth scan failed to start.", Toast.LENGTH_SHORT).show();
				}
			}

			@Override
			public void onScanning(BleDevice device) {
				String deviceName = device.getName();
				String deviceAddress = device.getMac();
				if(deviceName == null || deviceName.trim().isEmpty() || "NULL".equalsIgnoreCase(deviceName) || !deviceName.startsWith(sn)) {
					return;
				}

				BluetoothBean bluetoothBean = new BluetoothBean();
				bluetoothBean.setName(deviceName);
				bluetoothBean.setMac(deviceAddress);
				bluetoothBean.setRssi(String.valueOf(device.getRssi()));
				byte[] scanRecord = device.getScanRecord();
				bluetoothBean.setPreParse(Arrays.toString(scanRecord != null ? scanRecord : new byte[] {}));
				boolean isRepeat = false;
				for(int i = 0; i < bluetoothBeanList.size(); i++) {
					if(bluetoothBeanList.get(i).getMac().equals(deviceAddress)) {
						isRepeat = true;
						break;
					}
				}
				if(!isRepeat) {
					bluetoothBeanList.add(bluetoothBean);
				}
				bluetoothInfoAdapter.setNewInstance(removeDuplicate(bluetoothBeanList));
			}

			@Override
			public void onScanFinished(List<BleDevice> scanResultList) {
				isScanStarted = false;
				WaitDialogUtil.dismiss();
			}
		});
	}

	private void safeCancelScan() {
		if(!isScanStarted) {
			return;
		}
		try {
			BleManager.getInstance().cancelScan();
		}
		catch(RuntimeException e) {
			Log.w(TAG, "Ignoring scan stop failure before FastBLE scan initialization completed", e);
		}
		finally {
			isScanStarted = false;
		}
	}

	/**
	 * 移除重复的设备名(Remove duplicate device name)
	 */
	private List<BluetoothBean> removeDuplicate(List<BluetoothBean> list) {
		for(int i = 0; i < list.size() - 1; i++) {
			for(int j = list.size() - 1; j > i; j--) {
				if(list.get(j).getMac().equals(list.get(i).getMac())) {
					list.remove(j);
				}
			}
		}
		return list;
	}

	@SuppressLint("MissingPermission")
	private void connectBluetoothDevice(String mac) {
		if(!hasAllRequiredPermissions()) {
			acceptPermissions();
			return;
		}
		if(mac == null || mac.trim().isEmpty()) {
			Toast.makeText(this, "Bluetooth device address is unavailable.", Toast.LENGTH_SHORT).show();
			return;
		}
		BleManager.getInstance().connect(mac, new BleGattCallback()
		{
			@Override
			public void onStartConnect() {
				WaitDialogUtil.show(BleDeviceSearch.this, getString(R.string.connect));
			}

			@Override
			public void onConnectFail(BleDevice bleDevice, BleException exception) {
				WaitDialogUtil.dismiss();
				clearConnectionState();
				Toast.makeText(BleDeviceSearch.this, getString(R.string.connect_fail), Toast.LENGTH_SHORT).show();
			}

			@Override
			public void onConnectSuccess(BleDevice bleDevice, BluetoothGatt gatt, int status) {
				WaitDialogUtil.dismiss();
				initDevice(bleDevice);

				Toast.makeText(BleDeviceSearch.this, getString(R.string.connect_success), Toast.LENGTH_SHORT).show();
				uiHandler.postDelayed(() -> {
					if(isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
						return;
					}
					startActivity(new Intent(BleDeviceSearch.this, BleDeviceAdjust.class));
					finish();
				}, 250L);
			}

			@Override
			public void onDisConnected(boolean isActiveDisConnected, BleDevice device, BluetoothGatt gatt, int status) {
				clearConnectionState();
				Log.i("deep", "onDisConnected");
			}
		});
	}

	private void clearConnectionState() {
		IBluetoothManager.getInstance().connect_init = false;
		IBluetoothManager.getInstance().connectDevice = null;
	}

	//region 初始化用的方法
	private void initBluetoothInfoAdapter() {
		LinearLayoutManager linearLayoutManager = new LinearLayoutManager(BleDeviceSearch.this);
		bluetoothInfoAdapter = new BluetoothInfoAdapter(R.layout.recyclerview_item_bluetooth_info);
		bluetoothInfoAdapter.setOnItemClickListener((adapter, view, position) -> {
			BluetoothBean bluetoothBean = (BluetoothBean) adapter.getItem(position);
			if(bluetoothBean == null) {
				return;
			}
			safeCancelScan();
			Constant.DEVICE_NAME = bluetoothBean.getName();
			ss0 = String.valueOf(Constant.DEVICE_NAME);
			System.out.println("sn 227 : " + ss0);
			connectBluetoothDevice(bluetoothBean.getMac());

			String fileContent = readFile("installBit.txt", this); // In an Activity
			System.out.println("File Content: " + fileContent);

			if(!"1".equals(fileContent)) {
				System.out.println("File Content not 1: " + fileContent);
				fetchRegisteredSnAsync();
			} else {
				System.out.println("File Content 236: " + fileContent);

			}

try {
			String fileStamp = readFile("Tstamp.txt", this); // In an Activity

			if(!fileStamp.isEmpty()) {
			System.out.println("fileStamp 252 File Content: " + fileStamp);

			long NowStamp = System.currentTimeMillis();
			Log.i("NowStamp 255 ", "NowStamp: " + NowStamp);

			long OldStamp;
			try {
				fileStamp = readFile("Tstamp.txt", this); // In an Activity
				System.out.println("File Content 256: " + fileStamp);
			} catch (Exception e) {
				System.out.println("File Content 258: Na");
			}
			OldStamp = Long.parseLong(fileStamp);
			long yearStamp = OldStamp + 31536000000L +(86400000L * 15);

			Log.i("NowStamp 263 ", "NowStamp: " + NowStamp);
			System.out.println("NowStamp: " + NowStamp);
			System.out.println("yearStamp: " + yearStamp);
			System.out.println("Stamp Diff: " + (yearStamp - NowStamp));

			if (yearStamp - NowStamp < 1L) {
				Toast.makeText(this, "App 已到期，請更新!", Toast.LENGTH_LONG).show();
				//writeFile("installBit.txt", "0", BleDeviceSearch.this);
				deactivateSnAsync();
			} else if (yearStamp - NowStamp < (86400000L * 30)) {
				Toast.makeText(this, "App 即將到期，請更新!", Toast.LENGTH_LONG).show();
			}


		}

} catch (Exception e) {
	Log.e("Error", "Failed to read Tstamp.txt", e);
	// Handle the error gracefully
	String fileStamp = "111"; // Use a default value if needed
	Log.i("FileStamp", "Using default value for fileStamp: " + fileStamp);
}


		});

		binding.rvBluetoothInfo.setLayoutManager(linearLayoutManager);
		binding.rvBluetoothInfo.setAdapter(bluetoothInfoAdapter);
	}

	/**
	 * 初始化設備紀錄(Initialize device)
	 */
	private void initDevice(BleDevice bleDevice) {
		IBluetoothManager.getInstance().connectDevice = bleDevice;
		IBluetoothManager.getInstance().connect_init = false;
		IBluetoothManager.getInstance().setNotify();
	}


	/**
	 * 申請權限(acceptPermissions)
	 * 必須申請，不確定原因是什麼。但拿掉找不到光譜儀。
	 */
	private void acceptPermissions() {
		if(hasAllRequiredPermissions()) {
			startSearchWithBluetoothCheck();
			return;
		}
		permissionLauncher.launch(getRequiredPermissions());
	}

	private String[] getRequiredPermissions() {
		if(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
			return new String[] {
					Manifest.permission.BLUETOOTH_SCAN,
					Manifest.permission.BLUETOOTH_CONNECT
			};
		}
		return new String[] {
				Manifest.permission.ACCESS_FINE_LOCATION,
				Manifest.permission.ACCESS_COARSE_LOCATION
		};
	}

	private boolean hasAllRequiredPermissions() {
		for(String permission : getRequiredPermissions()) {
			if(ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
				return false;
			}
		}
		return true;
	}

	private void startSearchWithBluetoothCheck() {
		if(BluetoothAdapter.getDefaultAdapter() == null) {
			Toast.makeText(this, "Bluetooth is not supported on this device.", Toast.LENGTH_LONG).show();
			return;
		}
		if(isBluetoothEnabled()) {
			search();
			return;
		}
		enableBluetoothLauncher.launch(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
	}

	@SuppressLint("MissingPermission")
	private boolean isBluetoothEnabled() {
		return BleManager.getInstance().isBlueEnable();
	}

	private void fetchRegisteredSnAsync() {
		runInBackground(() -> {
			String result = executeGetRequest("https://fredkuo.idv.tw/myapi/getSn.php?sn=" + ss0, true);
			postToUiThread(() -> handleSnLookupResponse(result));
		});
	}

	private void handleSnLookupResponse(String result) {
		if(result.isEmpty()) {
			Log.w(TAG, "SN lookup returned an empty response");
			return;
		}

		try {
			JSONObject jsonObject = new JSONObject(result);
			ssn = jsonObject.getString("ssn");
			Log.d(TAG, "lookup ssn=" + ssn);

			if(ssn.equals(ss0)) {
				writeFile("installBit.txt", "1", BleDeviceSearch.this);
				writeFile("Tstamp.txt", String.valueOf(System.currentTimeMillis()), BleDeviceSearch.this);
				writeFile("snString.txt", ss0, BleDeviceSearch.this);
				registerSnAsync();
			}
			else {
				writeFile("installBit.txt", "0", BleDeviceSearch.this);
			}
		}
		catch(JSONException e) {
			Log.e(TAG, "Failed to parse SN lookup response", e);
		}
	}

	private void deactivateSnAsync() {
		runInBackground(() -> {
			executeGetRequest("https://fredkuo.idv.tw/myapi/deActiveSn.php?sn=" + ss0, false);
			writeFile("installBit.txt", "0", BleDeviceSearch.this);
		});
	}

	public void writeFile(String fileName, String content, Context context) {
		File file = new File(context.getFilesDir(), fileName); // Create or locate the file

		try (FileOutputStream fos = new FileOutputStream(file, false)) { // 'false' for overwriting
			fos.write(content.getBytes());
			fos.flush();
			System.out.println("File written successfully to: " + file.getAbsolutePath());
		} catch (IOException e) {
			Log.e(TAG, "Error writing file: " + fileName, e);
		}
	}


	public String readFile(String fileName, Context context) {
		File file = new File(context.getFilesDir(), fileName); // Locate the file

		if(!file.exists()) {
			return "";
		}

		StringBuilder content = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
			String line;
			while ((line = reader.readLine()) != null) {
				content.append(line).append("\n");
			}
		} catch (IOException e) {
			Log.e(TAG, "Error reading file: " + fileName, e);
			return "";
		}

		return content.toString().trim(); // Remove trailing newline
	}


	private void registerSnAsync() {
		runInBackground(() -> executeGetRequest("https://fredkuo.idv.tw/myapi/regSn.php?sn=" + ss0, false));
	}

	private void runInBackground(Runnable task) {
		networkExecutor.execute(() -> {
			try {
				task.run();
			}
			catch(Exception e) {
				Log.e(TAG, "Background task failed", e);
			}
		});
	}

	private void postToUiThread(Runnable action) {
		runOnUiThread(() -> {
			if(isFinishing() || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR1 && isDestroyed())) {
				return;
			}
			action.run();
		});
	}

	private String executeGetRequest(String urlString, boolean readResponseBody) {
		HttpURLConnection connection = null;
		try {
			URL url = new URL(urlString);
			connection = (HttpURLConnection) url.openConnection();
			connection.setRequestMethod("GET");

			if(!readResponseBody) {
				Log.d(TAG, "Request response code=" + connection.getResponseCode() + ", url=" + urlString);
				return "";
			}

			StringBuilder result = new StringBuilder();
			try (BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
				String line;
				while((line = reader.readLine()) != null) {
					result.append(line);
				}
			}
			return result.toString();
		}
		catch(IOException e) {
			Log.e(TAG, "HTTP GET failed for url=" + urlString, e);
			return "";
		}
		finally {
			if(connection != null) {
				connection.disconnect();
			}
		}
	}
	//endregion
}
