package com.example.bakeryapp;

import android.Manifest;
import android.app.Dialog;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.example.bakeryapp.adapter.BillAdapter;
import com.example.bakeryapp.bluetoothConnection.BTDeviceList;
import com.example.bakeryapp.databinding.ActivityBillGenerationBinding;
import com.example.bakeryapp.model.CategoriesItem;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;


public class BillGenerationActivity extends AppCompatActivity {

    private ActivityBillGenerationBinding binding;

    private BillAdapter billAdapter;

    private int reprinted = 0;

    private SessionManager sessionManager;
    private TextView txtInvoiceNumber;

    private ApiService apiService;
    private static BluetoothSocket btsocket;
    private static OutputStream btOutputStream;
    private static InputStream btinputstream;

    private ListView lst;
    private int Printwidth = 380;

    // Request codes for runtime permissions.
    private static final int REQUEST_ACCESS_COARSE_LOCATION = 1;
    private static final int REQUEST_BLUETOOTH_CONNECT = 123;

    byte FONT_TYPE;
    private ProgressBar pbar;

    int billID = 0;
    private ArrayList<CategoriesItem> itemList;

    private LoadingDialog loadingDialog;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBillGenerationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadingDialog = new LoadingDialog(BillGenerationActivity.this);

        // Initialize itemList if savedInstanceState is null
        if (savedInstanceState == null) {
            itemList = retrieveItemList(); // Retrieve the item list from SharedPreferences
            if (itemList == null) {
                itemList = new ArrayList<>(); // Initialize a new list if no items are found
            }
        } else {
            // Restore itemList from savedInstanceState
            itemList = savedInstanceState.getParcelableArrayList("itemList");
        }

        sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        apiService = RetrofitClient.getApiService(token);

        setSupportActionBar(binding.billToolBar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        lst = findViewById(R.id.itemListView);

        setCustomerDataInHeader();

        ArrayList<CategoriesItem> dataList = getIntent().getParcelableArrayListExtra("dataList");
        Log.d("Order", dataList.toString());
        saveItemList(dataList);


        billAdapter = new BillAdapter(BillGenerationActivity.this, itemList, lst);
        binding.itemListView.setAdapter(billAdapter);


        binding.printBill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                loadingDialog.startLoadingDialog();
                ArrayList<CategoriesItem> itemsWithQuantities = billAdapter.getBillItemsWithQuantities();
                Log.d("Order", itemsWithQuantities.toString());

                JSONArray jsonArray = new JSONArray();
                for (CategoriesItem item : itemsWithQuantities) {
                    JSONObject jsonObject = new JSONObject();
                    try {
                        jsonObject.put("item_id", item.getItem_id());
                        jsonObject.put("category_id", item.getCategory_id());
                        jsonObject.put("qty", item.getQuantity());
                        jsonObject.put("price", item.getItemPrice());
                        jsonArray.put(jsonObject);
                    } catch (JSONException e) {
                        e.printStackTrace();
                    }
                }
                double total = billAdapter.getTotal();
                sendOrderData(jsonArray, total);
                Log.d("order json", jsonArray.toString());
            }
        });

        binding.addMoreItem.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Intent intent = new Intent(BillGenerationActivity.this, CategoriesActivity.class);
                startActivity(intent);
            }
        });

        binding.cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Log.d("Shared", "Button Clicked");

                itemList.clear();
                clearItemList();
                billAdapter.notifyDataSetChanged();

                binding.itemListView.setAdapter(null);

                clearFooterTotal();

                printSharedPreferencesData();
                Intent intent = new Intent(BillGenerationActivity.this, MainActivity.class);
                startActivity(intent);

            }
        });

    }

    private void clearFooterTotal() {
        // Get the footer view if it exists
        View footerView = binding.itemListView.findViewWithTag("footer");
        if (footerView != null) {
            // Update the total price TextView in the footer view to 0
            TextView totalTextView = footerView.findViewById(R.id.billTotal);
            totalTextView.setText("0");
        }
    }

    private void setCustomerDataInHeader() {
        LayoutInflater inflater = getLayoutInflater();
        ViewGroup headerView = (ViewGroup) inflater.inflate(R.layout.bill_header, lst, false);
        lst.addHeaderView(headerView, null, true);

        TextView customerName = headerView.findViewById(R.id.name);
        TextView customerAddress = headerView.findViewById(R.id.address);
        TextView customerPhone = headerView.findViewById(R.id.phone);
        TextView gst = headerView.findViewById(R.id.gst);
        TextView dateView = headerView.findViewById(R.id.date);
        txtInvoiceNumber = headerView.findViewById(R.id.txtInvoiceNumber);

        String today = new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.getDefault())
                .format(new java.util.Date());
        dateView.setText(today);

        EditText custName = binding.customerName;
        custName.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                customerName.setText("To-" + charSequence.toString());
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        EditText custPhone = binding.customerPhone;
        custPhone.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                customerPhone.setText(charSequence.toString());
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        EditText custAdd = binding.customerAddress;
        custAdd.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                customerAddress.setText(charSequence.toString());
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });

        EditText custGst = binding.customerGst;
        custGst.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence charSequence, int i, int i1, int i2) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int i, int i1, int i2) {
                gst.setText(charSequence.toString());
            }

            @Override
            public void afterTextChanged(Editable editable) {
            }
        });
    }

    // Method to print SharedPreferences data to the console
    private void printSharedPreferencesData() {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        Map<String, ?> allEntries = sharedPreferences.getAll();
        for (Map.Entry<String, ?> entry : allEntries.entrySet()) {
            Log.d("SharedPreferencesData", entry.getKey() + ": " + entry.getValue().toString());
        }
    }

    private void saveItemList(ArrayList<CategoriesItem> newItemList) {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        Gson gson = new Gson();

        // Retrieve the existing list from SharedPreferences
        ArrayList<CategoriesItem> existingItemList = retrieveItemList();

        // Check if the existing list is null
        if (existingItemList == null) {
            existingItemList = new ArrayList<>();
        }

        // Update existing items' quantities or add new items to the list
        for (CategoriesItem newItem : newItemList) {
            boolean itemExists = false;
            for (CategoriesItem existingItem : existingItemList) {
                if (newItem.getItem_id().equals(existingItem.getItem_id())) {
                    // If the item already exists in the list, update its quantity
                    existingItem.setQuantity(newItem.getQuantity()); // Replace old quantity with new quantity
                    itemExists = true;
                    break;
                }
            }
            // If the item doesn't exist in the list, add it
            if (!itemExists) {
                existingItemList.add(newItem);
            }
        }

        // Display the updated list
        displayItemListFromSharedPreferences();

        // Convert the updated list to JSON
        String json = gson.toJson(existingItemList);

        // Save the updated list to SharedPreferences
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putString("itemList", json);

        // Save the quantity of each item to SharedPreferences
        for (CategoriesItem item : existingItemList) {
            editor.putInt(item.getItem_id(), item.getQuantity());
        }

        editor.apply();
    }

    private void displayItemListFromSharedPreferences() {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        Gson gson = new Gson();
        String json = sharedPreferences.getString("itemList", null);
        Type type = new TypeToken<ArrayList<CategoriesItem>>() {}.getType();
        ArrayList<CategoriesItem> itemListFromSharedPreferences = gson.fromJson(json, type);

        if (itemListFromSharedPreferences != null) {
            for (CategoriesItem item : itemListFromSharedPreferences) {
                Log.d("Item from SharedPreferences", "Item ID: " + item.getItem_id() + ", Item Name: " + item.getItemName() + ", Quantity: " + item.getQuantity() + ", Price: " + item.getItemPrice());
            }
        } else {
            Log.d("Item from SharedPreferences", "No items found in SharedPreferences");
        }
    }

    private ArrayList<CategoriesItem> retrieveItemList() {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        Gson gson = new Gson();
        String json = sharedPreferences.getString("itemList", null);
        Type type = new TypeToken<ArrayList<CategoriesItem>>() {}.getType();
        ArrayList<CategoriesItem> itemList = gson.fromJson(json, type);

        if (itemList != null) {
            // Retrieve item quantities from SharedPreferences and update them in the itemList
            for (CategoriesItem item : itemList) {
                // Retrieve quantity associated with each item id
                int quantity = sharedPreferences.getInt(item.getItem_id(), 0);
                // Update item quantity
                item.setQuantity(quantity);
            }
        }

        return itemList;
    }

    private void displaySavedItemList() {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        Gson gson = new Gson();
        String json = sharedPreferences.getString("itemList", null);
        Type type = new TypeToken<ArrayList<CategoriesItem>>() {}.getType();
        ArrayList<CategoriesItem> savedItemList = gson.fromJson(json, type);

        // Check if the savedItemList is not null
        if (savedItemList != null) {
            // Iterate over the saved items and update the quantities in itemList
            for (CategoriesItem savedItem : savedItemList) {
                boolean found = false;
                for (CategoriesItem item : itemList) {
                    if (savedItem.getItem_id().equals(item.getItem_id())) {
                        // Update the quantity of the corresponding item in itemList
                        item.setQuantity(savedItem.getQuantity());
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    // Add the saved item to itemList if it doesn't already exist
                    itemList.add(savedItem);
                }
            }

            // Iterate over the saved items and log/display them
            for (CategoriesItem item : savedItemList) {
                Log.d("SavedItemList", "Item: " + item.getItemName() + ", Quantity: " + item.getQuantity() + ", Price: " + item.getItemPrice());
            }
        } else {
            Log.d("SavedItemList", "No items found in the saved list");
        }

        // Update the RecyclerView adapter with the itemList
        if (billAdapter == null) {
            // Initialize a new adapter if it's null
            billAdapter = new BillAdapter(BillGenerationActivity.this, itemList, lst);
            binding.itemListView.setAdapter(billAdapter);
        } else {
            // Update existing adapter and notify data set changed
            billAdapter.setBillItem(itemList);
            billAdapter.notifyDataSetChanged();
        }
    }

    // Method to clear the SharedPreferences data
    private void clearItemList() {
        SharedPreferences sharedPreferences = getSharedPreferences("ItemList", MODE_PRIVATE);
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.clear(); // Clear all data associated with the "ItemList" key
        editor.apply();
    }


    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        // Save itemList to the bundle
        outState.putParcelableArrayList("itemList", itemList);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Log.d("BillGenerationActivity", "onResume: Retrieving SharedPreferences data...");
        displaySavedItemList(); // Optionally, display the saved items
    }

    @Override
    protected void onPause() {
        Log.d("BillGenerationActivity", "onPause: Saving SharedPreferences data...");
        super.onPause();
        // Save the list of items when the activity is paused
        itemList = billAdapter.getBillItemsWithQuantities();
        saveItemList(itemList);
    }

    @Override
    protected void onStop() {
        super.onStop();
        Log.d("BillGenerationActivity", "onStop: Retrieving SharedPreferences data...");
        // Check if the activity is finishing (i.e., the app is being closed)
        if (isFinishing()) {
            Log.d("BillGenerationActivity", "onStop: Clearing SharedPreferences data...");
            // Clear SharedPreferences data
            clearItemList();
        }

    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Log.d("BillGenerationActivity", "onDestroy: Retrieving SharedPreferences data...");
        if (isDestroyed()) {
            itemList.clear();
            clearItemList();
            billAdapter.notifyDataSetChanged();

            binding.itemListView.setAdapter(null);
        }
        if (isFinishing()) {
            itemList.clear();
            clearItemList();
            billAdapter.notifyDataSetChanged();

            binding.itemListView.setAdapter(null);
        }
    }


    private void sendOrderData(JSONArray jsonArray, Double total) {

        String totalPrice = String.valueOf(total);
        Log.d("order Total", totalPrice);

        String customer_name = binding.customerName.getText().toString().trim();
        Log.d("order name", customer_name);
        String customer_phone = binding.customerPhone.getText().toString().trim();
        Log.d("order name", customer_phone);
        String customer_address = binding.customerAddress.getText().toString().trim();

        String customer_gst = binding.customerGst.getText().toString().trim();
        Log.d("order name", customer_address);
        Call<ResponseBody> call = apiService.addOrder(jsonArray.toString(), totalPrice, customer_name, customer_address, customer_phone, customer_gst);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {

                if (response.isSuccessful()) {

                    loadingDialog.dismissLoadingDialog();

                    try {

                        String result = response.body().string();

                        JSONObject jsonObject = new JSONObject(result);

                        String orderId = jsonObject.getString("order_id");

                        txtInvoiceNumber.setText(orderId);

                    } catch (Exception e) {
                        e.printStackTrace();
                    }

                    Toast.makeText(BillGenerationActivity.this,
                            "Data Saved",
                            Toast.LENGTH_LONG).show();

                    connect();
                } else {
                    // Was missing before: dialog kept spinning forever on a
                    // non-2xx response, making it look like nothing happened.
                    loadingDialog.dismissLoadingDialog();
                    Toast.makeText(BillGenerationActivity.this, "Data not Saved", Toast.LENGTH_LONG).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                // Was missing before: dialog kept spinning forever on network
                // failure too.
                loadingDialog.dismissLoadingDialog();
                Toast.makeText(BillGenerationActivity.this, "Error", Toast.LENGTH_LONG).show();
            }
        });
    }

    /**
     * Returns true if we hold whatever Bluetooth permission this OS version
     * requires to open a socket / start the device picker.
     */
    private boolean hasBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT >= 31) { // Android 12 (S)
            return ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT)
                    == PackageManager.PERMISSION_GRANTED;
        } else {
            return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                    == PackageManager.PERMISSION_GRANTED;
        }
    }

    private void requestBluetoothConnectPermission() {
        if (Build.VERSION.SDK_INT >= 31) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.BLUETOOTH_CONNECT},
                    REQUEST_BLUETOOTH_CONNECT);
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.ACCESS_COARSE_LOCATION},
                    REQUEST_ACCESS_COARSE_LOCATION);
        }
    }

    protected void connect() {
        if (btsocket == null) {
            if (!hasBluetoothConnectPermission()) {
                requestBluetoothConnectPermission();
                // IMPORTANT: requestPermissions() is async. connect() is
                // re-invoked from onRequestPermissionsResult() below once the
                // user actually grants it - that call was missing before,
                // which is why nothing happened after tapping "Allow".
                return;
            }

            Intent BTIntent = new Intent(getApplicationContext(), BTDeviceList.class);
            this.startActivityForResult(BTIntent, BTDeviceList.REQUEST_CONNECT_BT);

        } else {

            OutputStream opstream = null;
            InputStream Instream = null;
            try {
                opstream = btsocket.getOutputStream();
                Instream = btsocket.getInputStream();
            } catch (IOException e) {
                e.printStackTrace();
            }
            btOutputStream = opstream;
            btinputstream = Instream;
            printLs();
        }

    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);

        if (requestCode == REQUEST_BLUETOOTH_CONNECT || requestCode == REQUEST_ACCESS_COARSE_LOCATION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                // Permission granted - retry the connect flow now.
                connect();
            } else {
                Toast.makeText(this, "Bluetooth permission is required to print the bill",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            btsocket = BTDeviceList.getSocket();
            if (btsocket != null) {
                printLs();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }


    private void printLs() {
        Log.d("Bluetooth", "Print function called");

        try {
            btOutputStream = btsocket.getOutputStream();

            lst.setDrawingCacheEnabled(true);
            lst.destroyDrawingCache();
            lst.buildDrawingCache();

            billAdapter.setPrintMode(true);

            Bitmap bitmap = getTransparentBitmapCopy(getWholeListViewItemsToBitmap(lst));

            billAdapter.setPrintMode(false);

            final Handler handler = new Handler(Looper.getMainLooper());
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    double constant = Printwidth / ((double) bitmap.getWidth());
                    printDemo(bitmap, (int) (bitmap.getWidth() * constant), (int) (bitmap.getHeight() * constant));
                }
            }, 200);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }

    }

    private Bitmap getTransparentBitmapCopy(Bitmap source) {
        int width = source.getWidth();
        int height = source.getHeight();
        Bitmap copy = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        int[] pixels = new int[width * height];
        source.getPixels(pixels, 0, width, 0, 0, width, height);
        copy.setPixels(pixels, 0, width, 0, 0, width, height);
        return copy;
    }

    public static Bitmap getWholeListViewItemsToBitmap(ListView listview) {

        ListAdapter adapter = listview.getAdapter();
        int itemscount = adapter.getCount();
        int allitemsheight = 0;
        List<Bitmap> bmps = new ArrayList<Bitmap>();

        for (int i = 0; i < itemscount; i++) {

            View childView = adapter.getView(i, null, listview);
            childView.measure(View.MeasureSpec.makeMeasureSpec(listview.getWidth(), View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));

            childView.layout(0, 0, childView.getMeasuredWidth(), childView.getMeasuredHeight());
            childView.setDrawingCacheEnabled(true);
            childView.buildDrawingCache();
            bmps.add(childView.getDrawingCache());
            allitemsheight += childView.getMeasuredHeight();
        }

        Bitmap bigbitmap = Bitmap.createBitmap(listview.getMeasuredWidth(), allitemsheight, Bitmap.Config.ARGB_8888);
        Canvas bigcanvas = new Canvas(bigbitmap);

        Paint paint = new Paint();
        int iHeight = 0;

        for (int i = 0; i < bmps.size(); i++) {
            Bitmap bmp = bmps.get(i);
            bigcanvas.drawBitmap(bmp, 0, iHeight, paint);
            iHeight += bmp.getHeight();
        }

        return bigbitmap;
    }

    protected void printDemo(Bitmap bitmap, int width, int height) {
        if (btsocket == null) {
            Intent BTIntent = new Intent(getApplicationContext(), BTDeviceList.class);
            this.startActivityForResult(BTIntent, BTDeviceList.REQUEST_CONNECT_BT);
        } else {
            OutputStream opstream = null;
            try {
                opstream = btsocket.getOutputStream();
            } catch (IOException e) {
                e.printStackTrace();
            }

            //print command
            try {
                byte[] printformat = {0x1B, 0 * 21, FONT_TYPE};

                printPhoto(bitmap, width, height);
                printNewLine();
                printNewLine();
                printNewLine();

                btOutputStream.flush();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public void printPhoto(Bitmap img, int width, int height) {
        try {
            Bitmap scaledBitmap = Bitmap.createScaledBitmap(img, width, height, true);
            Bitmap bitmap = Bitmap.createBitmap(scaledBitmap, 0, 0, width, height);

            if (bitmap != null) {
                byte[] command = Utils.decodeBitmap(bitmap);
                btOutputStream.write(PrinterCommands.ESC_ALIGN_LEFT);
                printText(command);
            } else {
                Log.e("Print Photo error", "the file isn't exists");
            }
        } catch (Exception e) {
            e.printStackTrace();
            Log.e("PrintTools", "the file isn't exists");
        }
    }

    private void printNewLine() {
        try {
            btOutputStream.write(PrinterCommands.FEED_LINE);
            btOutputStream.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }

    }

    private void printText(byte[] msg) {
        try {
            // Print normal text
            btOutputStream.write(msg);
            printNewLine();
        } catch (IOException e) {
            e.printStackTrace();
        }
        reconf();

    }

    private void reconf() {
        pbar = binding.pbar;
        if (pbar.isShown()) {
            pbar.setVisibility(View.GONE);
        }
        final Dialog dialog = new Dialog(BillGenerationActivity.this);
        dialog.setTitle("KD APPS - Bill generation - " + billID);
        dialog.setCancelable(true);
        dialog.setContentView(R.layout.dialog_ly);
        Button ybtn, cbtn;
        TextView msg = dialog.findViewById(R.id.msg);
        ybtn = dialog.findViewById(R.id.kbtn);
        cbtn = dialog.findViewById(R.id.Nbtn);
        msg.setText("Print another Copy??");
        ybtn.setText("REPRINT");
        cbtn.setText("CLOSE");
        dialog.show();
        ybtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                reprinted = reprinted + 1;
                btsocket = null;

                connect();
                dialog.dismiss();
            }
        });
        cbtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                itemList.clear();
                clearItemList();
                billAdapter.notifyDataSetChanged();

                binding.itemListView.setAdapter(null);

                clearFooterTotal();

                printSharedPreferencesData();
                Intent intent = new Intent(BillGenerationActivity.this, MainActivity.class);
                startActivity(intent);
            }
        });
    }

}