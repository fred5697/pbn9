package com.pbn.ct9.ui.memberCenter;
import android.os.Bundle;
import android.os.Handler;
import android.util.Log;
import android.widget.TextView;

import com.pbn.ct9.R;
import com.pbn.ct9.baseActivity.BluetoothBaseActivity;
import com.pbn.ct9.bean.AdjustBean;
import com.pbn.ct9.bean.DisplayParam;
import com.pbn.ct9.ble.IBluetoothManager;
import com.pbn.ct9.infra.api.apiManager.ApiDataCallback;
import com.pbn.ct9.infra.api.apiManager.EzPrintServiceApi;
import com.pbn.ct9.infra.api.model.request.RequestCheckDeviceSN;
import com.pbn.ct9.infra.api.model.responese.ResponseGetDeviceUserID;
import com.pbn.ct9.utils.Constant;
import com.pbn.ct9.utils.MessageDialogUtil;
import com.pbn.ct9.utils.WaitDialogUtil;
import com.pbn.ct9.utils.WindowInsetHelper;
import com.kongzue.dialog.v3.MessageDialog;

public class BleDeviceAdjust extends BluetoothBaseActivity
{
	private static final long NOTIFY_READY_TIMEOUT_MS = 3000L;
	private static final long NOTIFY_READY_POLL_INTERVAL_MS = 200L;
	private static final long DISPLAY_PARAM_RESPONSE_TIMEOUT_MS = 4000L;
	private final Handler uiHandler = new Handler();
	private boolean hasRetriedNotifySetup = false;
	private boolean isWaitingDisplayParamResponse = false;
	private final Runnable displayParamTimeoutRunnable = () -> {
		if(!isWaitingDisplayParamResponse) {
			return;
		}
		isWaitingDisplayParamResponse = false;
		WaitDialogUtil.dismiss();
		whiteAdjust();
	};

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_ble_device_adjust);
		WindowInsetHelper.enableEdgeToEdge(this);
		WindowInsetHelper.applySystemBarPadding(findViewById(android.R.id.content), true, true, true, true);
//		test();
		if(IBluetoothManager.getInstance().isConnected()) {
			waitForNotifyAndSetDisplayParam(System.currentTimeMillis() + NOTIFY_READY_TIMEOUT_MS);
		}
		else {
			useGenericOkMsgBox(getString(R.string.prompt_pair_spectrometer));
		}
	}

	@Override
	protected void onDestroy() {
		uiHandler.removeCallbacks(displayParamTimeoutRunnable);
		uiHandler.removeCallbacksAndMessages(null);
		super.onDestroy();
	}

	private void test() {
		EzPrintServiceApi api = new EzPrintServiceApi(this);
		RequestCheckDeviceSN req = new RequestCheckDeviceSN("CM41C81216");
		api.checkDeviceSn(req, new ApiDataCallback.onDataCallback<ResponseGetDeviceUserID>() {
			@Override public void onGetDataSuccess(ResponseGetDeviceUserID data) {
				Log.d("BleDeviceAdjust", "onGetDataSuccess: " + data.msg);
			}

			@Override public void onResponseFailure(String errMsg) {
				Log.d("BleDeviceAdjust", "onGetDataSuccess: " + errMsg);
			}

			@Override public void noInternet() {

			}
		});
	}

	//region 光譜儀設定預設參數
	private void waitForNotifyAndSetDisplayParam(long deadline) {
		if(isFinishing()) {
			return;
		}
		if(IBluetoothManager.getInstance().connect_init && IBluetoothManager.getInstance().isConnected()) {
			hasRetriedNotifySetup = false;
			setDeviceDisplayParam();
			return;
		}
		WaitDialogUtil.show(BleDeviceAdjust.this, getString(R.string.adjust_setting));
		if(IBluetoothManager.getInstance().isConnected() && !hasRetriedNotifySetup) {
			hasRetriedNotifySetup = true;
			IBluetoothManager.getInstance().setNotify();
		}
		if(System.currentTimeMillis() >= deadline) {
			WaitDialogUtil.dismiss();
			useGenericOkMsgBox(getString(R.string.ble_init_not_ready_retry));
			return;
		}
		uiHandler.postDelayed(() -> waitForNotifyAndSetDisplayParam(deadline), NOTIFY_READY_POLL_INTERVAL_MS);
	}

	private void setDeviceDisplayParam() {
		isWaitingDisplayParamResponse = true;
		uiHandler.removeCallbacks(displayParamTimeoutRunnable);
		uiHandler.postDelayed(displayParamTimeoutRunnable, DISPLAY_PARAM_RESPONSE_TIMEOUT_MS);
		IBluetoothManager.getInstance().displayParam = new DisplayParam();
		IBluetoothManager.getInstance().setOrder(Constant.SET_DEVICE_DISPLAY_PARAM);
		WaitDialogUtil.show(BleDeviceAdjust.this, getString(R.string.adjust_setting));
	}

	public void onSetDeviceDisplayParam(byte state) {
		super.onSetDeviceDisplayParam(state);

		isWaitingDisplayParamResponse = false;
		uiHandler.removeCallbacks(displayParamTimeoutRunnable);
		WaitDialogUtil.dismiss();
		if(state == 0x00) {
			whiteAdjust();
		}
		else {
			useGenericOkMsgBox(getString(R.string.spectrometer_init_failed));
		}
	}
	//endregion

	//region 光譜儀校正

	/**
	 * 白校準(後會透過廣播來做確認
	 */
	private void whiteAdjust() {

		MessageDialog.show(BleDeviceAdjust.this, "", "", "").setCancelable(true)
				.setCustomView(R.layout.dialog_adust_device, (dialog, v) -> {
					((TextView) v.findViewById(R.id.adjust_device_tittle)).setText(getString(R.string.white_adjust));
					((TextView) v.findViewById(R.id.adjust_device_tip)).setText(getString(R.string.white_adjust_tip));
					v.findViewById(R.id.adjust_device_btn).setOnClickListener(v1 -> {
						WaitDialogUtil.show(BleDeviceAdjust.this, getString(R.string.adjusting_wait));
						IBluetoothManager.getInstance().setOrder(Constant.WHITE_ADJUST);
					});

				});
	}

	/**
	 * 黑校準(後會透過廣播來做確認
	 */
	private void blackAdjust() {

		MessageDialog.show(BleDeviceAdjust.this, "", "", "").setCancelable(true)
				.setCustomView(R.layout.dialog_adust_device, (dialog, v) -> {
					((TextView) v.findViewById(R.id.adjust_device_tittle)).setText(getString(R.string.black_adjust));
					((TextView) v.findViewById(R.id.adjust_device_tip)).setText(getString(R.string.black_adjust_tip));
					v.findViewById(R.id.adjust_device_btn).setOnClickListener(v1 -> {
						WaitDialogUtil.show(BleDeviceAdjust.this, getString(R.string.adjusting_wait));
						IBluetoothManager.getInstance().setOrder(Constant.BLACK_ADJUST);
					});

				});
	}

	public void onWhiteAdjust(AdjustBean bean) {
		super.onWhiteAdjust(bean);

		isWaitingDisplayParamResponse = false;
		WaitDialogUtil.dismiss();
		if(bean.getAdjustState() == 0x00) {
			blackAdjust();
		}
		else {
			useGenericOkMsgBox(getString(R.string.adjust_fail));
		}
	}

	public void onBlackAdjust(AdjustBean bean) {
		super.onBlackAdjust(bean);

		WaitDialogUtil.dismiss();
		String msg = getString(R.string.adjust_fail);
		if(bean.getAdjustState() == 0x00) {
			IBluetoothManager.getInstance().adjust_success = true;
			msg = getString(R.string.adjust_success);
		}
		else {
			IBluetoothManager.getInstance().adjust_success = false;
		}

		useGenericOkMsgBox(msg);
	}
	//endregion

	private void useGenericOkMsgBox(String msg) {
		MessageDialogUtil.okMsgBox(BleDeviceAdjust.this, getString(R.string.calibration_message_title), msg, BleDeviceAdjust.this::finish);
	}

	@Override public void onBackPressed() {
		if(!IBluetoothManager.getInstance().adjust_success) {
			useGenericOkMsgBox(getString(R.string.calibrate_before_proceed));
		}
		else {
			super.onBackPressed();
		}
	}
}