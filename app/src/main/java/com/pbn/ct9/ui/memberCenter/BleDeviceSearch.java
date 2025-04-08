package com.pbn.ct9.ui.memberCenter;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothGatt;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.databinding.DataBindingUtil;
import androidx.databinding.ObservableField;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.clj.fastble.BleManager;
import com.clj.fastble.callback.BleGattCallback;
import com.clj.fastble.data.BleDevice;
import com.clj.fastble.exception.BleException;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.pbn.ct9.R;
import com.pbn.ct9.bean.BluetoothBean;
import com.pbn.ct9.ble.IBluetoothManager;
import com.pbn.ct9.databinding.ActivityBleDeviceSearchBinding;
import com.pbn.ct9.ui.adapter.BluetoothInfoAdapter;
import com.pbn.ct9.ui.home.HomeFragment;
import com.pbn.ct9.utils.Constant;
import com.pbn.ct9.utils.WaitDialogUtil;
import com.haoge.easyandroid.easy.EasyPermissions;
import com.inuker.bluetooth.library.BluetoothClient;
import com.inuker.bluetooth.library.beacon.Beacon;
import com.inuker.bluetooth.library.search.SearchRequest;
import com.inuker.bluetooth.library.search.SearchResult;
import com.inuker.bluetooth.library.search.response.SearchResponse;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import android.os.AsyncTask;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.Date;


import java.io.File;
import java.io.FileOutputStream;

import android.content.Context;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

import android.content.Context;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class BleDeviceSearch extends AppCompatActivity
{
	private ActivityBleDeviceSearchBinding binding;
	private final ObservableField<String> mMsg = new ObservableField<>("beforeInit");

	private BluetoothInfoAdapter bluetoothInfoAdapter;
	private final List<BluetoothBean> bluetoothBeanList = new ArrayList<>();
	private BluetoothClient mClient;
	private SearchRequest request;
	//public String sn="CM2012819";
	public String sn="CM";
	//public String sn="CM42570002";
	public String ss0="";
	public String ssn="";
	private static final int EXPIRATION_YEAR = 2024;
	private static final int EXPIRATION_MONTH = 11; // 0 for January, 11 for December
	private static final int EXPIRATION_DAY = 30;
	private static final int EXPIRATION_DAYS_AFTER_INSTALL = 365; // 1 year from install
	private static final int WARNING_DAYS_BEFORE_EXPIRATION = 30; // 1 month before expiration


	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
/*
		if (isAppExpired()) {
			// App has expired - show expiration message and exit
			Toast.makeText(this, "This app has expired. Please contact support.", Toast.LENGTH_LONG).show();
			finish();  // Closes the app or show an expiration screen
		} else if (isWarningPeriod()) {
			// Show warning message if the app is within one month of expiring
			Toast.makeText(this, "Your app will expire soon. Please renew or contact support.", Toast.LENGTH_LONG).show();
		}
*/
		binding = DataBindingUtil.setContentView(this, R.layout.activity_ble_device_search);
		binding.setActivityMsg(mMsg); //綁定 Layout 上 Data 的成員
//		binding.setActivity(this);

		binding.getActivityMsg().set("onCreate");
		acceptPermissions();
		initBluetoothInfoAdapter();
		mClient = new BluetoothClient(this); //需搭配 acceptPermissions()
		request = new SearchRequest.Builder()
				.searchBluetoothLeDevice(2500, 1)
//				.searchBluetoothClassicDevice(3000, 2)
				.build();

		search();
		mMsg.set("BluetoothSearch");
	}

	@Override protected void onDestroy() {
		super.onDestroy();
		mClient.stopSearch();
	}

	/**
	 * 搜尋藍芽設備。找到後新增到 List
	 */
	public void search() {
//		if(mClient.isBluetoothOpened())
		{
			WaitDialogUtil.show(BleDeviceSearch.this, getString(R.string.search_device));
			WaitDialogUtil.dismiss(3000);
			mClient.search(request, new SearchResponse()
			{
				@Override
				public void onSearchStarted() {}

				@SuppressLint("NotifyDataSetChanged") @Override
				public void onDeviceFounded(SearchResult device) {
					Beacon beacon = new Beacon(device.scanRecord);
					BluetoothBean bluetoothBean = new BluetoothBean();
					bluetoothBean.setName(device.getName());
					bluetoothBean.setMac(device.getAddress());
					bluetoothBean.setRssi(String.valueOf(device.rssi));
					bluetoothBean.setPreParse(Arrays.toString(beacon.mBytes));
					boolean isRepeat = false;
					if(!device.getName().equals("NULL") && device.getName().startsWith(sn)) {
						for(int i = 0; i < bluetoothBeanList.size(); i++) {
							if(bluetoothBeanList.get(i).getMac().equals(device.getName())) {
								isRepeat = true;
							}
						}
						if(!isRepeat) {
							bluetoothBeanList.add(bluetoothBean);
						}
					}
					bluetoothInfoAdapter.setNewInstance(removeDuplicate(bluetoothBeanList));
					bluetoothInfoAdapter.notifyDataSetChanged();
				}

				@Override
				public void onSearchStopped() {
				}

				@Override
				public void onSearchCanceled() {}
			});
		}
//		else {
//			mClient.openBluetooth();
//		}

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

	private void connectBluetoothDevice(String mac) {
		BleManager.getInstance().connect(mac, new BleGattCallback()
		{
			@Override
			public void onStartConnect() {
				WaitDialogUtil.show(BleDeviceSearch.this, getString(R.string.connect));
			}

			@Override
			public void onConnectFail(BleDevice bleDevice, BleException exception) {
				WaitDialogUtil.dismiss();
			}

			@Override
			public void onConnectSuccess(BleDevice bleDevice, BluetoothGatt gatt, int status) {
				WaitDialogUtil.dismiss();
				initDevice(bleDevice);

				Toast.makeText(BleDeviceSearch.this, getString(R.string.connect_success), Toast.LENGTH_SHORT).show();
				WaitDialogUtil.show(BleDeviceSearch.this, "準備開始校正", 2000, () -> {
					startActivity(new Intent(BleDeviceSearch.this, BleDeviceAdjust.class));
					finish();
				});
			}

			@Override
			public void onDisConnected(boolean isActiveDisConnected, BleDevice device, BluetoothGatt gatt, int status) {
				Log.i("deep", "onDisConnected");
			}
		});
	}

	//region 初始化用的方法
	private void initBluetoothInfoAdapter() {
		LinearLayoutManager linearLayoutManager = new LinearLayoutManager(BleDeviceSearch.this);
		bluetoothInfoAdapter = new BluetoothInfoAdapter(R.layout.recyclerview_item_bluetooth_info);
		bluetoothInfoAdapter.setOnItemClickListener((adapter, view, position) -> {
			BluetoothBean bluetoothBean = (BluetoothBean) adapter.getItem(position);
			mClient.stopSearch();
			Constant.DEVICE_NAME = bluetoothBean.getName();
			ss0 = String.valueOf(Constant.DEVICE_NAME);
			System.out.println("sn 227 : " + ss0);
			connectBluetoothDevice(bluetoothBean.getMac());

			String fileContent = readFile("installBit.txt", this); // In an Activity
			System.out.println("File Content: " + fileContent);

			if (!fileContent.equals("1")) {
				System.out.println("File Content not 1: " + fileContent);
				new GetDataSn().execute();
			} else {
				System.out.println("File Content 236: " + fileContent);

			}

try {
			String fileStamp = readFile("Tstamp.txt", this); // In an Activity

			if (!fileStamp.equals("")) {
			System.out.println("fileStamp 252 File Content: " + fileStamp);

			long NowStamp = System.currentTimeMillis();
			Log.i("NowStamp 255 ", "NowStamp: " + NowStamp);

			long OldStamp = 0;
			try {
				fileStamp = readFile("Tstamp.txt", this); // In an Activity
				System.out.println("File Content 256: " + fileStamp);
			} catch (Exception e) {
				System.out.println("File Content 258: Na");
			}
			OldStamp = Long.parseLong(fileStamp);
			long yearStamp = OldStamp + 31536000000L +(86400000L * 15);
			long increment = 86400000L * 365; // 31,104,000,000 milliseconds (safe for long)
			//NowStamp = NowStamp + increment;

			Log.i("NowStamp 263 ", "NowStamp: " + NowStamp);
			System.out.println("NowStamp: " + NowStamp);
			System.out.println("yearStamp: " + yearStamp);
			System.out.println("Stamp Diff: " + (yearStamp - NowStamp));

			if (yearStamp - NowStamp < 1L) {
				Toast.makeText(this, "App 已到期，請更新!", Toast.LENGTH_LONG).show();
				//writeFile("installBit.txt", "0", BleDeviceSearch.this);
				new deActiveSn().execute();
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
		IBluetoothManager.getInstance().setNotify();
		IBluetoothManager.getInstance().connect_init = true;
	}

	/**
	 * 申請權限(acceptPermissions)
	 * 必須申請，不確定原因是什麼。但拿掉找不到光譜儀。
	 */
	private void acceptPermissions() {
		EasyPermissions.create(
				Manifest.permission.ACCESS_FINE_LOCATION,
				Manifest.permission.ACCESS_COARSE_LOCATION,
				Manifest.permission.BLUETOOTH_SCAN,
				Manifest.permission.BLUETOOTH_ADMIN,
				Manifest.permission.BLUETOOTH_CONNECT
		).request(this);
	}

	private boolean isAppExpired() {
		Date currentDate = new Date();

		// Define the hardcoded expiration date
		Calendar expirationCalendar = Calendar.getInstance();
		expirationCalendar.set(EXPIRATION_YEAR, EXPIRATION_MONTH, EXPIRATION_DAY, 0, 0, 0);
		Date expirationDate = expirationCalendar.getTime();

		return currentDate.after(expirationDate);
	}

	// Check if we are within the warning period (one month before expiration)
	private boolean isWarningPeriod() {
		Date currentDate = new Date();

		// Define the hardcoded expiration date
		Calendar expirationCalendar = Calendar.getInstance();
		expirationCalendar.set(EXPIRATION_YEAR, EXPIRATION_MONTH, EXPIRATION_DAY, 0, 0, 0);
		expirationCalendar.add(Calendar.DAY_OF_YEAR, -WARNING_DAYS_BEFORE_EXPIRATION);  // Move back by 30 days for warning
		Date warningDate = expirationCalendar.getTime();

		// If the current date is after the warning date but before expiration, show warning
		return currentDate.after(warningDate) && !isAppExpired();
	}

	private class GetDataSn extends AsyncTask<Void, Void, String> {
		@Override
		protected String doInBackground(Void... voids) {
			String result = "";
			try {
				//URL url = new URL("https://fredkuo.idv.tw/myapi/getSqlDataDeCo3.php?getCo="+mEditText2.getText());// Change this URL to your PHP script URL
				URL url = new URL("https://fredkuo.idv.tw/myapi/getSn.php?sn="+ss0);// Change this URL to your PHP script URL
				//URL url = new URL("https://pbnapi.ddns.net/myapi/getSn.php?sn="+ss0);// Change this URL to your PHP script URL
				System.out.println(" Ur in 345 ss0:"+ss0);

				HttpURLConnection connection = (HttpURLConnection) url.openConnection();
				connection.setRequestMethod("GET");

				// Read response
				BufferedReader reader = new BufferedReader(new InputStreamReader(connection.getInputStream()));
				String line;
				while ((line = reader.readLine()) != null) {
					result += line;
				}
				reader.close();
			} catch (IOException e) {
				e.printStackTrace();
			}
			System.out.println(" Ur in 724 CoCode:"+result);
			JsonObject jsonObject = new Gson().fromJson(result, JsonObject.class);

			return result;
		}


		@Override
		protected void onPostExecute(String result) {
			super.onPostExecute(result);
			// Process the result obtained from the PHP script
			Log.d("Response", result);
			// Update UI or perform further processing

			try {
				JSONObject jsonObject = new JSONObject(result);
				//String rgbS = jsonObject.getString("rgbS");


				ssn = jsonObject.getString("ssn");
				Log.d("ss0 line 704", ssn);
				Log.d("ssn line 705", ssn);

				if (ssn.equals(ss0)) {
					Log.d("ssn line 328", ss0);
					writeFile("installBit.txt", "1", BleDeviceSearch.this); // In an Activity // In an Activity
					writeFile("Tstamp.txt", String.valueOf(System.currentTimeMillis()), BleDeviceSearch.this); // In an Activity // In an Activity
					writeFile("snString.txt", ss0, BleDeviceSearch.this);
					new regSn().execute();
				}
				else {
					Log.d("ssn line 333", ssn);
					writeFile("installBit.txt", "0", BleDeviceSearch.this); // In an Activity // In an Activity
				}


			} catch (JSONException e) {

				Log.d("ssn line 705", ssn);

				Log.d("ssn line 704", ssn);
				e.printStackTrace();
			}




		}


	}

	private class deActiveSn extends AsyncTask<Void, Void, String> {
		@Override
		protected String doInBackground(Void... voids) {

			try {
				//URL url = new URL("https://fredkuo.idv.tw/myapi/getSqlDataDeCo3.php?getCo="+mEditText2.getText());// Change this URL to your PHP script URL
				URL url = new URL("https://fredkuo.idv.tw/myapi/deActiveSn.php?sn=" + ss0);// Change this URL to your PHP script URL
				//URL url = new URL("https://pbnapi.ddns.net/myapi/getSn.php?sn="+ss0);// Change this URL to your PHP script URL
				System.out.println(" Ur in 406 ss0:" + ss0);
				HttpURLConnection connection = (HttpURLConnection) url.openConnection();
				// Get the response code
				int responseCode = connection.getResponseCode();
				System.out.println("Response Code: " + responseCode);

			} catch (IOException e) {
				e.printStackTrace();
			}
			System.out.println(" Ur in 415 CoCode:" + ss0);
			writeFile("installBit.txt", "0", BleDeviceSearch.this); // In an Activity // In an Activity
			//writeFile("Tstamp.txt", String.valueOf(System.currentTimeMillis()), BleDeviceSearch.this); // In an Activity // In an Activity
			//Toast.makeText(this, "App 已到期，請更新!", Toast.LENGTH_LONG).show();
			//showTimedMessageDialog("", "請先登錄序號!");
			return null;
		}
	}

	public void writeFile(String fileName, String content, Context context) {
		File file = new File(context.getFilesDir(), fileName); // Create or locate the file

		try (FileOutputStream fos = new FileOutputStream(file, false)) { // 'false' for overwriting
			fos.write(content.getBytes());
			fos.flush();
			System.out.println("File written successfully to: " + file.getAbsolutePath());
		} catch (IOException e) {
			e.printStackTrace();
			System.err.println("Error writing file: " + e.getMessage());
		}
	}


	public String readFile(String fileName, Context context) {
		File file = new File(context.getFilesDir(), fileName); // Locate the file

		if (!file.exists()) {
			return "File not found!";
		}

		StringBuilder content = new StringBuilder();
		try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
			String line;
			while ((line = reader.readLine()) != null) {
				content.append(line).append("\n");
			}
		} catch (IOException e) {
			e.printStackTrace();
			return "Error reading file: " + e.getMessage();
		}

		return content.toString().trim(); // Remove trailing newline
	}


	private class regSn extends AsyncTask<Void, Void, String> {
		@Override
		protected String doInBackground(Void... voids) {

			try {
				//URL url = new URL("https://fredkuo.idv.tw/myapi/getSqlDataDeCo3.php?getCo="+mEditText2.getText());// Change this URL to your PHP script URL
				URL url = new URL("https://fredkuo.idv.tw/myapi/regSn.php?sn=" + ss0);// Change this URL to your PHP script URL
				//URL url = new URL("https://pbnapi.ddns.net/myapi/getSn.php?sn="+ss0);// Change this URL to your PHP script URL
				System.out.println(" Ur in 814 ss0:" + ss0);
				HttpURLConnection connection = (HttpURLConnection) url.openConnection();
				// Get the response code
				int responseCode = connection.getResponseCode();
				System.out.println("Response Code: " + responseCode);

			} catch (IOException e) {
				e.printStackTrace();
			}
			System.out.println(" Ur in 415 CoCode:" + ss0);
			return null;
		}
	}


	}
	//endregion

