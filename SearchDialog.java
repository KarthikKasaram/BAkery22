package com.example.bakeryapp;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;

import androidx.annotation.NonNull;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

public class SearchDialog extends Dialog {

    private Activity activity;
    private AlertDialog dialog;
    private MaterialButton cancelButton;

    private MaterialButton okButton;

    private TextInputEditText editText;

    public SearchDialog(Activity myActivity) {
        super(myActivity);
        activity = myActivity;
        // Inflate the layout and create the dialog
        LayoutInflater layoutInflater = activity.getLayoutInflater();
        View dialogView = layoutInflater.inflate(R.layout.search_dialog, null);
        // Build the dialog
        AlertDialog.Builder builder = new AlertDialog.Builder(activity);
        builder.setView(dialogView);
        builder.setCancelable(true);
        dialog = builder.create();
        // Set the content view of the dialog
        dialog.setView(dialogView, 0, 0, 0, 0); // Set margins to 0 to avoid conflicts
        // Find and initialize the cancel button
        cancelButton = dialogView.findViewById(R.id.searchCancel);
        okButton=dialogView.findViewById(R.id.searchSuccess);
        editText=dialogView.findViewById(R.id.searchEditText);
    }

    public MaterialButton getCancelButton() {
        return cancelButton;
    }

    public MaterialButton getOkButton(){
        return  okButton;
    }

    public TextInputEditText getEditText(){
        return editText;
    }

    void startLoadingDialog() {
        // Check if dialog is null to avoid IllegalStateException
        if (dialog != null) {
            dialog.show();
        }
    }

    void dismissLoadingDialog() {
        // Check if dialog is null to avoid IllegalStateException
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
    }
}
