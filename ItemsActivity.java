package com.example.bakeryapp;

import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.Toast;

import com.example.bakeryapp.adapter.ItemsAdapter;
import com.example.bakeryapp.databinding.ActivityItemsBinding;
import com.example.bakeryapp.databinding.DialogAddItemBinding;
import com.example.bakeryapp.databinding.DialogEditItemBinding;
import com.example.bakeryapp.model.CategoriesItem;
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

public class ItemsActivity extends AppCompatActivity implements ItemsAdapter.OnItemActionListener {

    private ActivityItemsBinding binding;

    private SessionManager sessionManager;

    // Items the user has checked, sent along to BillGenerationActivity
    private ArrayList<CategoriesItem> dataList;

    // Full list currently shown in the RecyclerView
    private ArrayList<CategoriesItem> itemList;

    private ApiService apiService;

    private LoadingDialog loadingDialog;

    private ItemsAdapter itemsAdapter;

    private String categoryId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityItemsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadingDialog = new LoadingDialog(ItemsActivity.this);
        loadingDialog.startLoadingDialog();

        categoryId = getIntent().getStringExtra("category_id");
        String categoryName = getIntent().getStringExtra("category_name");

        dataList = new ArrayList<>();
        itemList = new ArrayList<>();

        sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        apiService = RetrofitClient.getApiService(token);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
            actionBar.setTitle(categoryName);
        }

        setupRecyclerView();
        getItemsData(categoryId);

        binding.addItemToBill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                if (dataList.isEmpty()) {
                    Toast.makeText(ItemsActivity.this, "Select an Item", Toast.LENGTH_LONG).show();
                } else {
                    Intent intent = new Intent(ItemsActivity.this, BillGenerationActivity.class);
                    intent.putParcelableArrayListExtra("dataList", dataList);
                    startActivity(intent);
                }
            }
        });

        binding.addItemFab.setOnClickListener(v -> showAddItemDialog());
    }

    private void setupRecyclerView() {
        RecyclerView recyclerView = binding.itemsRecyclerView;
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        itemsAdapter = new ItemsAdapter(itemList, this);
        recyclerView.setAdapter(itemsAdapter);
    }

    private void getItemsData(String categoryId) {
        Call<ResponseBody> call = apiService.getItemsData(categoryId);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();

                if (response.isSuccessful() && response.body() != null) {
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        itemList.clear();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String itemName = jsonObject.getString("name");
                            String itemPrice = jsonObject.getString("price");
                            String item_id = jsonObject.getString("id");
                            String category_id = jsonObject.getString("category_id");

                            int serialNumber = i + 1;
                            itemList.add(new CategoriesItem(item_id, category_id, serialNumber, itemName, itemPrice));
                        }

                        // Refresh once after the full list is built, not per-row
                        itemsAdapter.notifyDataSetChanged();

                    } catch (JSONException | IOException e) {
                        Log.e("ItemsActivity", "Failed to parse items", e);
                        Toast.makeText(ItemsActivity.this, "Failed to load items", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    Toast.makeText(ItemsActivity.this, "Failed to load items", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Log.d("Token", "Item Api call failed");
                Toast.makeText(ItemsActivity.this, "Network error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ---------- checkbox selection (feeds the bill) ----------

    @Override
    public void onItemChecked(CategoriesItem item) {
        if (!dataList.contains(item)) {
            dataList.add(item);
        }
    }

    @Override
    public void onItemUnchecked(CategoriesItem item) {
        dataList.remove(item);
    }

    // ---------- add ----------

    private void showAddItemDialog() {
        LayoutInflater inflater = LayoutInflater.from(this);
        DialogAddItemBinding dialogBinding = DialogAddItemBinding.inflate(inflater);

        // Pre-fill with the category we're currently viewing; user can override if needed
        if (categoryId != null) {
            dialogBinding.etAddItemCategoryId.setText(categoryId);
        }

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add Item")
                .setView(dialogBinding.getRoot())
                .setPositiveButton("Add", null) // set below so it doesn't auto-dismiss on invalid input
                .setNegativeButton("Cancel", (d, which) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String itemName = dialogBinding.etAddItemName.getText() == null ? "" :
                        dialogBinding.etAddItemName.getText().toString().trim();
                String price = dialogBinding.etAddItemPrice.getText() == null ? "" :
                        dialogBinding.etAddItemPrice.getText().toString().trim();
                String catId = dialogBinding.etAddItemCategoryId.getText() == null ? "" :
                        dialogBinding.etAddItemCategoryId.getText().toString().trim();

                if (itemName.isEmpty() || price.isEmpty() || catId.isEmpty()) {
                    Toast.makeText(ItemsActivity.this, "All fields are required", Toast.LENGTH_SHORT).show();
                    return;
                }

                addItemApi(itemName, price, catId, dialog);
            });
        });

        dialog.show();
    }

    private void addItemApi(String itemName, String price, String catId, AlertDialog dialog) {
        loadingDialog.startLoadingDialog();

        Call<ResponseBody> call = apiService.addItem(itemName, price, catId);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();

                if (response.isSuccessful()) {
                    Toast.makeText(ItemsActivity.this, "Item added successfully", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();

                    // Only insert into this screen's list if it belongs to the category being viewed
                    if (categoryId != null && categoryId.equals(catId)) {
                        String newItemId = extractIdFromResponse(response.body());
                        int serialNumber = itemList.size() + 1;
                        CategoriesItem newItem = new CategoriesItem(
                                newItemId != null ? newItemId : "", catId, serialNumber, itemName, price);
                        itemList.add(newItem);
                        itemsAdapter.notifyItemInserted(itemList.size() - 1);
                    }
                } else {
                    Toast.makeText(ItemsActivity.this, "Failed to add item", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Toast.makeText(ItemsActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // Best-effort extraction of the new item's id if your API returns one,
    // e.g. {"id": "12", "name": "..."} or {"data": {"id": "12"}}.
    // If your API doesn't return an id, the row is still added but a subsequent
    // edit/delete on it won't work until the list is refreshed from the server.
    private String extractIdFromResponse(ResponseBody body) {
        if (body == null) return null;
        try {
            String raw = body.string();
            JSONObject json = new JSONObject(raw);
            if (json.has("id")) {
                return json.getString("id");
            }
            if (json.has("data")) {
                JSONObject data = json.getJSONObject("data");
                if (data.has("id")) {
                    return data.getString("id");
                }
            }
        } catch (Exception e) {
            Log.d("ItemsActivity", "Could not extract new item id from response");
        }
        return null;
    }

    // ---------- edit ----------

    @Override
    public void onItemEdit(CategoriesItem item) {
        showEditDialog(item);
    }

    private void showEditDialog(CategoriesItem item) {
        LayoutInflater inflater = LayoutInflater.from(this);
        DialogEditItemBinding dialogBinding = DialogEditItemBinding.inflate(inflater);

        dialogBinding.etItemName.setText(item.getItemName());
        dialogBinding.etItemPrice.setText(item.getItemPrice());
        dialogBinding.etCategoryId.setText(item.getCategory_id());

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Update Item")
                .setView(dialogBinding.getRoot())
                .setPositiveButton("Update", null) // set below so it doesn't auto-dismiss on invalid input
                .setNegativeButton("Cancel", (d, which) -> d.dismiss())
                .create();

        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String newName = dialogBinding.etItemName.getText() == null ? "" :
                        dialogBinding.etItemName.getText().toString().trim();
                String newPrice = dialogBinding.etItemPrice.getText() == null ? "" :
                        dialogBinding.etItemPrice.getText().toString().trim();
                String newCategoryId = dialogBinding.etCategoryId.getText() == null ? "" :
                        dialogBinding.etCategoryId.getText().toString().trim();

                if (newName.isEmpty() || newPrice.isEmpty() || newCategoryId.isEmpty()) {
                    Toast.makeText(ItemsActivity.this, "All fields are required", Toast.LENGTH_SHORT).show();
                    return;
                }

                updateItemApi(item, newName, newPrice, newCategoryId, dialog);
            });
        });

        dialog.show();
    }

    private void updateItemApi(CategoriesItem item, String newName, String newPrice,
                               String newCategoryId, AlertDialog dialog) {
        loadingDialog.startLoadingDialog();

        Call<ResponseBody> call = apiService.updateItem(item.getItem_id(), newName, newPrice, newCategoryId);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();

                if (response.isSuccessful()) {
                    item.setItemName(newName);
                    item.setItemPrice(newPrice);
                    item.setCategory_id(newCategoryId);

                    itemsAdapter.notifyDataSetChanged();
                    Toast.makeText(ItemsActivity.this, "Item updated successfully", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                } else {
                    Toast.makeText(ItemsActivity.this, "Failed to update item", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Toast.makeText(ItemsActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ---------- delete ----------

    @Override
    public void onItemDelete(CategoriesItem item, int position) {
        new AlertDialog.Builder(this)
                .setTitle("Delete Item")
                .setMessage("Delete \"" + item.getItemName() + "\"? This cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> deleteItemApi(item, position))
                .setNegativeButton("Cancel", (dialog, which) -> dialog.dismiss())
                .show();
    }

    private void deleteItemApi(CategoriesItem item, int position) {
        loadingDialog.startLoadingDialog();

        Call<ResponseBody> call = apiService.deleteItem(item.getItem_id());
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();

                if (response.isSuccessful()) {
                    dataList.remove(item);
                    itemList.remove(position);
                    itemsAdapter.notifyItemRemoved(position);
                    itemsAdapter.notifyItemRangeChanged(position, itemList.size());
                    Toast.makeText(ItemsActivity.this, "Item deleted", Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(ItemsActivity.this, "Failed to delete item", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Toast.makeText(ItemsActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }
}