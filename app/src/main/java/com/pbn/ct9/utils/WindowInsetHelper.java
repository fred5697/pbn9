package com.pbn.ct9.utils;

import android.view.View;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

public final class WindowInsetHelper
{
	private WindowInsetHelper() {
	}

	public static void enableEdgeToEdge(@NonNull AppCompatActivity activity) {
		WindowCompat.setDecorFitsSystemWindows(activity.getWindow(), false);
	}

	public static void applySystemBarPadding(@NonNull View view, boolean left, boolean top, boolean right, boolean bottom) {
		final int initialLeft = view.getPaddingLeft();
		final int initialTop = view.getPaddingTop();
		final int initialRight = view.getPaddingRight();
		final int initialBottom = view.getPaddingBottom();
		ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
			Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
			v.setPadding(
					initialLeft + (left ? systemBars.left : 0),
					initialTop + (top ? systemBars.top : 0),
					initialRight + (right ? systemBars.right : 0),
					initialBottom + (bottom ? systemBars.bottom : 0)
			);
			return insets;
		});
		ViewCompat.requestApplyInsets(view);
	}
}

