package com.example.bakeryapp;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.os.Bundle;
import android.util.Log;
import android.widget.Toast;

import com.example.bakeryapp.adapter.CompletedOrderItemsAdapter;
import com.example.bakeryapp.databinding.ActivityCompletedOrderItemsBinding;
import com.example.bakeryapp.model.CompletedOrderItems;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CompletedOrderItemsActivity extends AppCompatActivity {

    private ActivityCompletedOrderItemsBinding binding;
    private SessionManager sessionManager;
    private ApiService apiService;
    private ArrayList<CompletedOrderItems> orderItemList;

    private LoadingDialog loadingDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCompletedOrderItemsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadingDialog=new LoadingDialog(CompletedOrderItemsActivity.this);
        loadingDialog.startLoadingDialog();

        setSupportActionBar(binding.orderItemsToolBar);
        ActionBar actionBar=getSupportActionBar();
        if(actionBar!=null){
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();

        apiService = RetrofitClient.getApiService(token);

        String orderId = getIntent().getStringExtra("orderId");
        Toast.makeText(CompletedOrderItemsActivity.this, orderId, Toast.LENGTH_SHORT).show();

        getCompletedOrderItemsList(orderId);
    }

    private void getCompletedOrderItemsList(String orderId) {
        Call<ResponseBody> call = apiService.getCompletedOrderItems(orderId);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        Log.d("OrderItems", jsonArray.toString());
                        orderItemList = new ArrayList<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String categoryName = jsonObject.getString("catname");
                            String itemName = jsonObject.getString("itemname");
                            String orderId = jsonObject.getString("order_id");
                            String quantity = jsonObject.getString("qty");
                            String price = jsonObject.getString("price");

                            orderItemList.add(new CompletedOrderItems(categoryName, itemName, orderId, quantity, price));
                            setRecyclerView(orderItemList);
                        }
                    } catch (JSONException | IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {

            }
        });
    }

    private void setRecyclerView(ArrayList<CompletedOrderItems> orderItemList) {
        RecyclerView recyclerView = binding.orderItemsRecyclerView;
        RecyclerView.LayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);

        CompletedOrderItemsAdapter completedOrderItemsAdapter = new CompletedOrderItemsAdapter(orderItemList);
        recyclerView.setAdapter(completedOrderItemsAdapter);
    }
}