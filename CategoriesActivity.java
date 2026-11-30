package com.example.bakeryapp;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.ActionBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import android.content.Intent;
import android.os.Bundle;
import android.util.Log;

import com.example.bakeryapp.adapter.CategoriesAdapter;
import com.example.bakeryapp.databinding.ActivityCategoriesBinding;
import com.example.bakeryapp.model.Categories;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class CategoriesActivity extends AppCompatActivity implements CategoriesAdapter.OnItemClickListener {

    private ActivityCategoriesBinding binding;
    private ApiService apiService;
    private SessionManager sessionManager;
    private List<Categories> categoriesList;
    private LoadingDialog loadingDialog;

    // NEW: launcher that refreshes the list when ManageCategoryActivity finishes with RESULT_OK
    private final ActivityResultLauncher<Intent> manageCategoryLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK) {
                    getCategoriesData();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCategoriesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        loadingDialog = new LoadingDialog(CategoriesActivity.this);
        loadingDialog.startLoadingDialog();

        sessionManager = new SessionManager(this);
        String token = sessionManager.getToken();
        apiService = RetrofitClient.getApiService(token);

        ActionBar actionBar = getSupportActionBar();
        if (actionBar != null) {
            actionBar.setDisplayHomeAsUpEnabled(true);
        }

        // NEW: FAB launches Add-Category screen
        binding.addCategoryFab.setOnClickListener(v -> {
            Intent intent = new Intent(CategoriesActivity.this, ManageCategoryActivity.class);
            manageCategoryLauncher.launch(intent);
        });

        getCategoriesData();
    }

    private void getCategoriesData() {
        Log.d("Token", "Api Call Made");
        Call<ResponseBody> call = apiService.getCategoryData();
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    try {
                        JSONArray jsonArray = new JSONArray(response.body().string());
                        categoriesList = new ArrayList<>();

                        for (int i = 0; i < jsonArray.length(); i++) {
                            JSONObject jsonObject = jsonArray.getJSONObject(i);
                            String imageUrl = jsonObject.getString("image");
                            String categoryId = jsonObject.getString("id");
                            String categoryName = jsonObject.getString("name");
                            categoriesList.add(new Categories(imageUrl, categoryId, categoryName));
                        }
                        setRecyclerView(categoriesList);
                    } catch (JSONException | IOException e) {
                        throw new RuntimeException(e);
                    }
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                Log.d("Token Error", "Failed to fetch categories data", t);
            }
        });
    }

    private void setRecyclerView(List<Categories> categoriesList) {
        RecyclerView recyclerView = binding.categoriesRecyclerView;
        RecyclerView.LayoutManager layoutManager = new GridLayoutManager(this, 2);
        recyclerView.setLayoutManager(layoutManager);

        CategoriesAdapter adapter = new CategoriesAdapter(categoriesList, this, this);

        // NEW: wire the edit-icon click to launch edit mode
        adapter.setOnEditClickListener(category -> {
            Intent intent = new Intent(CategoriesActivity.this, ManageCategoryActivity.class);
            intent.putExtra("category_id", category.getCategory_id());
            intent.putExtra("category_name", category.getName());
            intent.putExtra("category_image", category.getImageResource());
            manageCategoryLauncher.launch(intent);
        });

        recyclerView.setAdapter(adapter);
    }

    @Override
    public void onItemClick(Categories categories) {
        Intent intent = new Intent(CategoriesActivity.this, ItemsActivity.class);
        intent.putExtra("category_id", categories.getCategory_id());
        intent.putExtra("category_name", categories.getName());
        startActivity(intent);
    }
}