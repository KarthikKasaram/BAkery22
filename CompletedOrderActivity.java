package com.example.bakeryapp;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.Manifest;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothSocket;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.util.Log;

import androidx.core.util.Pair;

import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import com.example.bakeryapp.adapter.CompletedOrderAdapter;
import com.example.bakeryapp.bluetoothConnection.BTDeviceList;
import com.example.bakeryapp.databinding.ActivityCompletedOrderBinding;
import com.example.bakeryapp.model.CompletedOrder;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputEditText;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CompletedOrderActivity extends AppCompatActivity {

    private ActivityCompletedOrderBinding binding;

    private ApiService apiService;

    private SessionManager sessionManager;

    private List<CompletedOrder> completedOrderList;

    private LoadingDialog loadingDialog;

    private SearchDialog searchDialog;

    private Dialog dialog;
    private CompletedOrder currentModel;

    private static BluetoothSocket btsocket;
    private static OutputStream btoutputstream;
    private static InputStream btinputstream;
    public static int LSBMAX_LINE_CHARS = 32;
    public static int MBMAX_LINE_CHARS = 16;
    public static int LSMAX_LINE_CHARS = 32;
    byte FONT_TYPE;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCompletedOrderBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadingDialog = new LoadingDialog(CompletedOrderActivity.this);

        loadingDialog.startLoadingDialog();

        searchDialog = new SearchDialog(CompletedOrderActivity.this);

        sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        apiService = RetrofitClient.getApiService(token);
        setSupportActionBar(binding.orderToolBar);
        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        getCompletedOrderData();

        Chip chip1 = binding.chip1;
        chip1.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                searchDialog.startLoadingDialog();
                TextInputEditText searchEditText = searchDialog.getEditText();
                MaterialButton cancelButton = searchDialog.getCancelButton();
                cancelButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Log.d("Button", "Button CLicked");
                        searchEditText.setText("");
                        searchDialog.dismissLoadingDialog();
                    }
                });

                MaterialButton okButton = searchDialog.getOkButton();
                okButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        loadingDialog.startLoadingDialog();
                        String searchText = searchEditText.getText().toString().trim();
                        if (searchText.isEmpty()) {
                            Toast.makeText(CompletedOrderActivity.this, "Enter Customer Name.", Toast.LENGTH_SHORT).show();
                        } else {
                            filterOrderByCustomerName(searchText);
                            searchEditText.setText("");
                            searchDialog.dismissLoadingDialog();
                        }

                    }
                });
            }
        });

        Chip chip2 = binding.chip2;
        chip2.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                searchDialog.startLoadingDialog();
                TextInputEditText searchEditText = searchDialog.getEditText();
                searchEditText.setInputType(InputType.TYPE_CLASS_PHONE);
                MaterialButton cancelButton = searchDialog.getCancelButton();
                cancelButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        Log.d("Button", "Button CLicked");
                        searchEditText.setText("");
                        searchDialog.dismissLoadingDialog();
                    }
                });

                MaterialButton okButton = searchDialog.getOkButton();
                okButton.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        loadingDialog.startLoadingDialog();
                        String searchText = searchEditText.getText().toString().trim();
                        if (searchText.isEmpty()) {
                            Toast.makeText(CompletedOrderActivity.this, "Enter Customer Phone", Toast.LENGTH_SHORT).show();
                        } else {
                            filterOrderByCustomerPhone(searchText);
                            searchEditText.setText("");
                            searchDialog.dismissLoadingDialog();
                        }

                    }
                });
            }
        });

        Chip chip3 = binding.chip3;
        chip3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showDateDialog();
            }
        });

        binding.btnPrint.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                showAlertDialog();
            }
        });

    }

    @Override
    protected void onResume() {
        super.onResume();
        getCompletedOrderData();
    }

    private void showAlertDialog() {
        new AlertDialog.Builder(CompletedOrderActivity.this)
                .setTitle("Print Report")
                .setMessage("Do you want to print order report?")
                .setPositiveButton("Yes", (dialog, which) -> {
                    connect();
                })
                .setNegativeButton("No", (dialog, which) -> {
                    // User clicked "No," dismiss the dialog
                    dialog.dismiss();
                })
                .show();
    }


    private void showDateDialog() {
        MaterialDatePicker<Pair<Long, Long>> datePicker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText("Select Date Range")
                .setTheme(R.style.ThemeMaterialCalendar)
                .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            loadingDialog.startLoadingDialog();
            Long startDate = selection.first;
            Long endDate = selection.second;

            Date startDateObj = new Date(startDate);
            Date endDateObj = new Date(endDate);

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()); // Update date format
            String startDateString = sdf.format(startDateObj);
            String endDateString = sdf.format(endDateObj);

            try {
                // Convert formatted date strings back to Date objects
                Date startDateFormatted = sdf.parse(startDateString);
                Date endDateFormatted = sdf.parse(endDateString);

                // Call the filterByDate method with the Date objects
                filterOrderByDate(startDateFormatted, endDateFormatted);
            } catch (ParseException e) {
                e.printStackTrace();
            }

//            Toast.makeText(CompletedOrderActivity.this, "Selected Date Range: " + startDateString + " to " + endDateString, Toast.LENGTH_SHORT).show();
        });

        datePicker.show(getSupportFragmentManager(), datePicker.toString());
    }


    private void filterOrderByDate(Date startDate, Date endDate) {
        Log.d("Token", "Api Call Made");
        Call<ResponseBody> call = apiService.getCompletedOrderData();
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    Log.d("Token Order", "Order Api call made");
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        Log.d("Token Completed Order", jsonArray.toString());

                        completedOrderList = new ArrayList<>();
                        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

                        // Format dates into readable strings
                        SimpleDateFormat displayDateFormat = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
                        String startDateString = displayDateFormat.format(startDate);
                        String endDateString = displayDateFormat.format(endDate);

                        binding.dateTextView.setText("Order Data from: " + startDateString + " to " + endDateString);
                        double total = 0;

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String dateOfOrderStr = jsonObject.getString("created_at");
                            Date dateOfOrder = sdf.parse(dateOfOrderStr);

                            if (dateOfOrder.after(startDate) && dateOfOrder.before(endDate)) { // Check if date is within the selected range
                                String id = jsonObject.getString("id");
                                String customerName = jsonObject.getString("customer_name");
                                String customerPhone = jsonObject.getString("customer_phone");
                                String customerAddress = jsonObject.getString("customer_address");
                                String orderQuantity = jsonObject.getString("qty");
                                String orderPrice = jsonObject.getString("item_price");
                                String orderTotal = jsonObject.getString("total");

                                total += Double.parseDouble(orderTotal);

                                binding.orderTotal.setText(String.valueOf(total));

                                currentModel = new CompletedOrder(id, customerName, customerAddress, customerPhone, dateOfOrderStr, orderQuantity, orderTotal);

                                completedOrderList.add(currentModel);
                            }
                        }

                        setRecyclerView(completedOrderList);

                    } catch (JSONException | IOException | ParseException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                Log.d("Token Order", "Order Api call not made");
            }
        });
    }


    private void filterOrderByCustomerName(String searchText) {
        Log.d("Token", "Api Call Made");
        Call<ResponseBody> call = apiService.getCompletedOrderData();
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    Log.d("Token Order", "Order Api call made");
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        Log.d("Token Completed Order", jsonArray.toString());


                        completedOrderList = new ArrayList<>();
                        binding.dateTextView.setText("Order Data for: " + searchText);

                        double total = 0;

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String customer_Name = jsonObject.getString("customer_name");

                            if (customer_Name != null && customer_Name.equalsIgnoreCase(searchText)) {
                                String id = jsonObject.getString("id");
                                String customerName = jsonObject.getString("customer_name");
                                String customerPhone = jsonObject.getString("customer_phone");
                                String customerAddress = jsonObject.getString("customer_address");
                                String orderQuantity = jsonObject.getString("qty");
                                String orderDate = jsonObject.getString("created_at");
                                String orderPrice = jsonObject.getString("item_price");
                                String orderTotal = jsonObject.getString("total");

                                total += Double.parseDouble(orderTotal);

                                binding.orderTotal.setText(String.valueOf(total));

                                currentModel = new CompletedOrder(id, customerName, customerAddress, customerPhone, orderDate, orderQuantity, orderTotal);

                                completedOrderList.add(currentModel);
                            }
                        }

                        setRecyclerView(completedOrderList);

                    } catch (JSONException | IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                Log.d("Token Order", "Order Api call not made");
            }
        });
    }

    private void filterOrderByCustomerPhone(String searchText) {
        Log.d("Token", "Api Call Made");
        Call<ResponseBody> call = apiService.getCompletedOrderData();
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    Log.d("Token Order", "Order Api call made");
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        Log.d("Token Completed Order", jsonArray.toString());


                        completedOrderList = new ArrayList<>();
                        binding.dateTextView.setText("Order Data for: " + searchText);

                        double total = 0;

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String customer_phone = jsonObject.getString("customer_phone");

                            if (customer_phone != null && customer_phone.equals(searchText)) {
                                String id = jsonObject.getString("id");
                                String customerName = jsonObject.getString("customer_name");
                                String customerPhone = jsonObject.getString("customer_phone");
                                String customerAddress = jsonObject.getString("customer_address");
                                String orderQuantity = jsonObject.getString("qty");
                                String orderDate = jsonObject.getString("created_at");
                                String orderPrice = jsonObject.getString("item_price");
                                String orderTotal = jsonObject.getString("total");

                                total += Double.parseDouble(orderTotal);

                                binding.orderTotal.setText(String.valueOf(total));

                                currentModel = new CompletedOrder(id, customerName, customerAddress, customerPhone, orderDate, orderQuantity, orderTotal);

                                completedOrderList.add(currentModel);
                            }
                        }

                        setRecyclerView(completedOrderList);

                    } catch (JSONException | IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                Log.d("Token Order", "Order Api call not made");
            }
        });
    }


    private void getCompletedOrderData() {
        Log.d("Token", "Api Call Made");
        Call<ResponseBody> call = apiService.getCompletedOrderData();
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    Log.d("Token Order", "Order Api call made");
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        Log.d("Token Completed Order", jsonArray.toString());

                        completedOrderList = new ArrayList<>();
                        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());
                        Calendar calendar = Calendar.getInstance();
                        calendar.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY); // Set to Monday of current week

                        // Find next Sunday
                        int daysUntilNextSunday = Calendar.SUNDAY - calendar.get(Calendar.DAY_OF_WEEK);
                        calendar.add(Calendar.DAY_OF_YEAR, daysUntilNextSunday);

                        Date monday = calendar.getTime();

                        // Set to next Sunday
                        calendar.add(Calendar.DAY_OF_YEAR, 7);

                        Date sunday = calendar.getTime();

                        // Format dates into readable strings
                        SimpleDateFormat displayDateFormat = new SimpleDateFormat("MMM dd, yyyy", Locale.getDefault());
                        String mondayString = displayDateFormat.format(monday);
                        String sundayString = displayDateFormat.format(sunday);

                        binding.dateTextView.setText("Order Data from: " + mondayString + " to " + sundayString);

                        double total = 0;
                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String dateOfOrderStr = jsonObject.getString("created_at");
                            Date dateOfOrder = sdf.parse(dateOfOrderStr);

                            if (dateOfOrder.after(monday) && dateOfOrder.before(sunday)) { // Check if date is within Monday to next Sunday
                                String id = jsonObject.getString("id");
                                String customerName = jsonObject.getString("customer_name");
                                String customerPhone = jsonObject.getString("customer_phone");
                                String customerAddress = jsonObject.getString("customer_address");
                                String orderQuantity = jsonObject.getString("qty");
                                String orderPrice = jsonObject.getString("item_price");
                                String orderTotal = jsonObject.getString("total");

                                total += Double.parseDouble(orderTotal);

                                binding.orderTotal.setText(String.valueOf(total));

                                currentModel = new CompletedOrder(id, customerName, customerAddress, customerPhone, dateOfOrderStr, orderQuantity, orderTotal);

                                completedOrderList.add(currentModel);
                            }
                        }

                        setRecyclerView(completedOrderList);

                    } catch (JSONException | IOException | ParseException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Log.d("Token Order", "Order Api call not made");
            }
        });
    }


    private void setRecyclerView(List<CompletedOrder> completedOrderList) {

        RecyclerView recyclerView = binding.completedOrderRecyclerView;
        RecyclerView.LayoutManager layoutManager = new LinearLayoutManager(this);

        recyclerView.setLayoutManager(layoutManager);

        CompletedOrderAdapter completedOrderAdapter = new CompletedOrderAdapter(completedOrderList);
        recyclerView.setAdapter(completedOrderAdapter);

        completedOrderAdapter.setOnItemClickListener(new CompletedOrderAdapter.OnItemClickListener() {
            @Override
            public void onItemClick(String orderId) {
                Intent intent = new Intent(CompletedOrderActivity.this, CompletedOrderItemsActivity.class);
                intent.putExtra("orderId", orderId);
                startActivity(intent);
            }
        });
    }


    protected void connect() {
        if (btsocket == null) {
            if (Build.VERSION.SDK_INT < 23) {
                Intent BTIntent = new Intent(getApplicationContext(), BTDeviceList.class);
                this.startActivityForResult(BTIntent, BTDeviceList.REQUEST_CONNECT_BT);
            } else {
                int permissioncheck = checkSelfPermission("android.permission.ACCESS_COARSE_LOCATION");
                // permissioncheck += checkSelfPermission("Manifest.permission.ACCESS_COARSE_LOCATION");
                if (permissioncheck != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
                } else {
                    Intent BTIntent = new Intent(getApplicationContext(), BTDeviceList.class);
                    this.startActivityForResult(BTIntent, BTDeviceList.REQUEST_CONNECT_BT);
                }
            }
        } else {

            OutputStream opstream = null;
            InputStream Instream = null;
            try {
                opstream = btsocket.getOutputStream();
                Instream = btsocket.getInputStream();
            } catch (IOException e) {
                e.printStackTrace();
            }
            btoutputstream = opstream;
            btinputstream = Instream;
            printLs();

        }

    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            btsocket = BTDeviceList.getSocket();
            if (btsocket != null) {
                printLs();
//                listenForData();
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void printLs() {

        Log.d("TicketId4", "Printcalled");
//        Log.d("TicketId3", ticketId);

        int BMax = 0, Smax = 0, Imax = 0;
        byte[] nomalchar;
        byte[] bigchar;
        byte[] headr;
        byte[] cent;
        byte[] righ;
        BMax = LSBMAX_LINE_CHARS;
        Imax = MBMAX_LINE_CHARS;
        Smax = LSMAX_LINE_CHARS;
        nomalchar = new byte[]{0x1B, 0x21, 0X08};
        bigchar = new byte[]{0x1B, 0x21, 0X20};
        headr = new byte[]{0x1B, 0x21, 0X10};


        try {
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            btoutputstream = btsocket.getOutputStream();

            Date today = new Date();
            DateFormat formatter = new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
            SimpleDateFormat timeFormatter = new SimpleDateFormat("hh:mm:00", Locale.getDefault());
            String todayStr = formatter.format(today);
            String formattedTime = timeFormatter.format(today);

            /*HEADING START */
            String agency_name = "", agency_address1 = "", agency_address2 = "";

            agency_name = "Orders Report";

            String agency_name_formatted_to_printer = format_string_to_center_for_printer(agency_name, BMax);

            // Line 1: printed-on date/time (today, always)
            String datedStr = "Date:" + todayStr + " Time:" + formattedTime;

            // Line 2: whichever order-data range/filter is currently shown on screen
            // e.g. "Order Data from: Jan 01, 2026 to Jan 07, 2026" or "Order Data for: John"
            String orderRangeStr = binding.dateTextView.getText().toString().trim();


            String str = String.format("%-8s %-5s %-10s %-5s\n", "Cust N.", "Add.", "Phn.", "Total");


            TextView amt = binding.orderTotal;

            String total = "TOTAl AMOUNT : " + amt.getText().toString().trim();

            String datedStr_formatted_to_printer = format_string_for_print(datedStr, Smax);
            String orderRangeStr_formatted_to_printer = format_string_for_print(orderRangeStr, Smax);
            String str_formatted_to_printer = format_string_for_print(str, Smax);
            String total_formatted_toprinter = format_string_for_print(total, Smax);


            String thank_you = "Thank you!!";
            String thank_you_formatted_to_printer = format_string_to_center_for_printer(thank_you, Smax);

            String dashedLine_formatted_to_printer = format_dashed_line_for_printer(Smax);
            String blankLine_formatted_to_printer = format_blank_line_for_printer(Imax);

            btoutputstream.write(nomalchar, 0, nomalchar.length);
            // Bill Header Printer
            btoutputstream.write(dashedLine_formatted_to_printer.getBytes(), 0, dashedLine_formatted_to_printer.getBytes().length);
            btoutputstream.write(headr, 0, headr.length);

            btoutputstream.write(agency_name_formatted_to_printer.getBytes(), 0, agency_name_formatted_to_printer.getBytes().length);
            btoutputstream.write(nomalchar, 0, nomalchar.length);
            btoutputstream.write(dashedLine_formatted_to_printer.getBytes(), 0, dashedLine_formatted_to_printer.getBytes().length);
            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);

            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);
            btoutputstream.write(datedStr_formatted_to_printer.getBytes(), 0, datedStr_formatted_to_printer.getBytes().length);
            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);
            btoutputstream.write(orderRangeStr_formatted_to_printer.getBytes(), 0, orderRangeStr_formatted_to_printer.getBytes().length);
            btoutputstream.write(dashedLine_formatted_to_printer.getBytes(), 0, dashedLine_formatted_to_printer.getBytes().length);
            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);

            btoutputstream.write(str_formatted_to_printer.getBytes(), 0, str_formatted_to_printer.getBytes().length);

            StringBuilder orderDetails = new StringBuilder();
            for (CompletedOrder order : completedOrderList) {
                String customer_name = formatFixedWidth(order.getCustomerName(), 8);
                String address = formatFixedWidth(order.getCustomerAddress(), 5);
                String phone = formatFixedWidth(order.getCustomerPhone(), 10);
                String amount = formatFixedWidth(order.getTotal(), 5);

                // Append ticket details for each ticket
                String formattedTicket = String.format("%-8s %-5s %-10s %-5s\n", customer_name, address, phone, amount);
                orderDetails.append(formattedTicket);

            }

            btoutputstream.write(orderDetails.toString().getBytes());
            btoutputstream.write(dashedLine_formatted_to_printer.getBytes(), 0, dashedLine_formatted_to_printer.getBytes().length);
            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);
            btoutputstream.write(total_formatted_toprinter.getBytes(), 0, total_formatted_toprinter.getBytes().length);
            btoutputstream.write(dashedLine_formatted_to_printer.getBytes(), 0, dashedLine_formatted_to_printer.getBytes().length);
            btoutputstream.write(blankLine_formatted_to_printer.getBytes(),0,blankLine_formatted_to_printer.getBytes().length);
            btoutputstream.write(blankLine_formatted_to_printer.getBytes(),0,blankLine_formatted_to_printer.getBytes().length);
            btoutputstream.write(blankLine_formatted_to_printer.getBytes(),0,blankLine_formatted_to_printer.getBytes().length);
            btoutputstream.write("\n".getBytes(), 0, "\n".getBytes().length);
            btoutputstream.write(bigchar, 0, bigchar.length);


            btoutputstream.flush();


        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private void printNewLine() {
        try {
            btoutputstream.write(PrinterCommands.FEED_LINE);
            btoutputstream.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }

    }

    private String formatFixedWidth(String data, int width) {
        if (data.length() > width) {
            return data.substring(0, width); // Truncate if data is too long
        } else {
            return String.format("%-" + width + "s", data); // Pad with spaces if data is too short
        }
    }

    protected String format_string_to_center_for_printer(String printLine, int MAX_LINE_CHARS) {
        int lineCharCount = printLine.length();
        int leftOver = MAX_LINE_CHARS - lineCharCount;

        String retVal = "";
        if (leftOver > 0) {
            int startPadding = leftOver / 2;
            int endPadding = MAX_LINE_CHARS - startPadding - lineCharCount;
            for (int i = 0; i < startPadding; i++) {
                retVal += " ";
            }
            retVal += printLine;
            for (int j = 0; j < endPadding; j++) {
                retVal += " ";
            }
            return retVal;
        } else {
            retVal += printLine;

            return retVal;
        }

    }


    protected String format_string_for_print(String stringToPrint, int MAX_LINE_CHARS) {
        StringBuilder retVal = new StringBuilder();
        int printCount = stringToPrint.length();

        if (printCount > MAX_LINE_CHARS) {
            // Fixed: cast to double BEFORE dividing, or integer division
            // truncates the line count (e.g. 47/32 = 1 instead of 2),
            // which is why longer text was getting cut off.
            int divInt = (int) Math.ceil((double) printCount / MAX_LINE_CHARS);

            for (int i = 0; i < divInt; i++) {
                int start = i * MAX_LINE_CHARS;
                int end = Math.min(start + MAX_LINE_CHARS, printCount);
                String chunk = stringToPrint.substring(start, end);

                // Pad the last (shorter) chunk with spaces so width stays consistent
                if (chunk.length() < MAX_LINE_CHARS) {
                    StringBuilder padded = new StringBuilder(chunk);
                    for (int k = chunk.length(); k < MAX_LINE_CHARS; k++) {
                        padded.append(" ");
                    }
                    chunk = padded.toString();
                }

                retVal.append(chunk);

                // Newline between wrapped lines (not after the very last one)
                if (i < divInt - 1) {
                    retVal.append("\n");
                }
            }
        } else {
            int leftOver = MAX_LINE_CHARS - printCount;
            retVal.append(stringToPrint);
            for (int i = 0; i < leftOver; i++) {
                retVal.append(" ");
            }
        }

        return retVal.toString();
    }

    protected String format_dashed_line_for_printer(int MAX_LINE_CHARS) {
        String retVal = "";
        for (int i = 0; i < MAX_LINE_CHARS; i++) {
            retVal += "-";
        }

        return retVal;
    }

    protected String format_blank_line_for_printer(int MAX_LINE_CHARS) {
        String retVal = "";
        for (int i = 0; i < MAX_LINE_CHARS; i++) {
            retVal += " ";
        }

        return retVal;
    }
}