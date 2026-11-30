package com.example.bakeryapp;

import android.app.AlertDialog;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.example.bakeryapp.databinding.ActivityManageCategoryBinding;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class ManageCategoryActivity extends AppCompatActivity {

    private ActivityManageCategoryBinding binding;
    private ApiService apiService;
    private LoadingDialog loadingDialog;

    private String categoryId;      // null => Add mode, non-null => Edit mode
    private Uri selectedImageUri;   // newly picked image, if any

    private final ActivityResultLauncher<String> imagePickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    binding.categoryImageView.setImageURI(uri);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityManageCategoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        SessionManager sessionManager = new SessionManager(this);
        apiService = RetrofitClient.getApiService(sessionManager.getToken());
        loadingDialog = new LoadingDialog(this);

        binding.manageCategoryToolbar.setNavigationOnClickListener(v -> finish());

        categoryId = getIntent().getStringExtra("category_id");
        String categoryName = getIntent().getStringExtra("category_name");
        String categoryImage = getIntent().getStringExtra("category_image");
        String existingPrice = getIntent().getStringExtra("category_price");

        boolean isEditMode = categoryId != null;

        if (isEditMode) {
            binding.manageCategoryToolbar.setTitle("Edit Category");
            binding.categoryNameEditText.setText(categoryName);
            if (existingPrice != null) {
                binding.categoryPriceEditText.setText(existingPrice);
            }
            if (categoryImage != null) {
                String fullImageUrl = categoryImage.startsWith("http")
                        ? categoryImage
                        : RetrofitClient.BASE_URL + categoryImage;
                Glide.with(this)
                        .load(fullImageUrl)
                        .placeholder(R.drawable.bg_image1)
                        .into(binding.categoryImageView);
            }
            binding.deleteCategoryButton.setVisibility(android.view.View.VISIBLE);
        } else {
            binding.manageCategoryToolbar.setTitle("Add Category");
            binding.deleteCategoryButton.setVisibility(android.view.View.GONE);
        }

        binding.imageCardView.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));
        binding.changeImageText.setOnClickListener(v -> imagePickerLauncher.launch("image/*"));

        binding.saveCategoryButton.setOnClickListener(v -> saveCategory(isEditMode));
        binding.deleteCategoryButton.setOnClickListener(v -> confirmDelete());
    }

    private void saveCategory(boolean isEditMode) {
        String name = binding.categoryNameEditText.getText() != null
                ? binding.categoryNameEditText.getText().toString().trim() : "";

        if (name.isEmpty()) {
            binding.nameInputLayout.setError("Name is required");
            return;
        }
        binding.nameInputLayout.setError(null);

        String price = binding.categoryPriceEditText.getText() != null
                ? binding.categoryPriceEditText.getText().toString().trim() : "";

        if (price.isEmpty()) {
            binding.priceInputLayout.setError("Price is required");
            return;
        }
        binding.priceInputLayout.setError(null);

        if (!isEditMode && selectedImageUri == null) {
            Toast.makeText(this, "Please select an image", Toast.LENGTH_SHORT).show();
            return;
        }

        loadingDialog.startLoadingDialog();

        if (!isEditMode) {
            // ADD mode: upload image first, then create category with returned link
            uploadImageThenAddCategory(name, price);
        } else if (selectedImageUri != null) {
            // EDIT mode with a new image picked: upload it first, then update with the new link
            uploadImageThenUpdateCategory(name, price);
        } else {
            // EDIT mode, no new image: straight update
            android.util.Log.d("SaveCategory", "EDIT mode (no image change) -> id=" + categoryId + " name=" + name + " price=" + price);
            apiService.updateCategory(categoryId, name, price).enqueue(saveCallback());
        }
    }

    private void uploadImageThenAddCategory(String name, String price) {
        MultipartBody.Part imagePart = uriToMultipart(selectedImageUri, "image");

        apiService.uploadImage(imagePart).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    String bodyText = "";
                    try {
                        if (response.errorBody() != null) bodyText = response.errorBody().string();
                    } catch (Exception e) {
                        bodyText = "could not read error body: " + e.getMessage();
                    }
                    android.util.Log.e("UploadImage", "FAILED code=" + response.code() + " body=" + bodyText);
                    Toast.makeText(ManageCategoryActivity.this, "Image upload failed (" + response.code() + ")", Toast.LENGTH_SHORT).show();
                    return;
                }

                String link;
                try {
                    String raw = response.body() != null ? response.body().string() : "";
                    android.util.Log.d("UploadImage", "SUCCESS body=" + raw);
                    JSONObject json = new JSONObject(raw);
                    link = json.optString("link", null);
                } catch (Exception e) {
                    loadingDialog.dismissLoadingDialog();
                    android.util.Log.e("UploadImage", "Failed to parse upload response", e);
                    Toast.makeText(ManageCategoryActivity.this, "Could not read upload response", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (link == null || link.isEmpty()) {
                    loadingDialog.dismissLoadingDialog();
                    Toast.makeText(ManageCategoryActivity.this, "Upload response missing image link", Toast.LENGTH_SHORT).show();
                    return;
                }

                android.util.Log.d("SaveCategory", "ADD mode -> name=" + name + " price=" + price + " link=" + link);
                apiService.addCategory(name, price, link).enqueue(saveCallback());
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                android.util.Log.e("UploadImage", "NETWORK FAILURE", t);
                Toast.makeText(ManageCategoryActivity.this, "Upload error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void uploadImageThenUpdateCategory(String name, String price) {
        MultipartBody.Part imagePart = uriToMultipart(selectedImageUri, "image");

        apiService.uploadImage(imagePart).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                if (!response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    String bodyText = "";
                    try {
                        if (response.errorBody() != null) bodyText = response.errorBody().string();
                    } catch (Exception e) {
                        bodyText = "could not read error body: " + e.getMessage();
                    }
                    android.util.Log.e("UploadImage", "FAILED code=" + response.code() + " body=" + bodyText);
                    Toast.makeText(ManageCategoryActivity.this, "Image upload failed (" + response.code() + ")", Toast.LENGTH_SHORT).show();
                    return;
                }

                String link;
                try {
                    String raw = response.body() != null ? response.body().string() : "";
                    android.util.Log.d("UploadImage", "SUCCESS body=" + raw);
                    JSONObject json = new JSONObject(raw);
                    link = json.optString("link", null);
                } catch (Exception e) {
                    loadingDialog.dismissLoadingDialog();
                    android.util.Log.e("UploadImage", "Failed to parse upload response", e);
                    Toast.makeText(ManageCategoryActivity.this, "Could not read upload response", Toast.LENGTH_SHORT).show();
                    return;
                }

                if (link == null || link.isEmpty()) {
                    loadingDialog.dismissLoadingDialog();
                    Toast.makeText(ManageCategoryActivity.this, "Upload response missing image link", Toast.LENGTH_SHORT).show();
                    return;
                }

                android.util.Log.d("SaveCategory", "EDIT mode (new image) -> id=" + categoryId + " name=" + name + " price=" + price + " link=" + link);
                apiService.updateCategoryWithImage(categoryId, name, price, link).enqueue(saveCallback());
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                android.util.Log.e("UploadImage", "NETWORK FAILURE", t);
                Toast.makeText(ManageCategoryActivity.this, "Upload error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private Callback<ResponseBody> saveCallback() {
        return new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();
                if (response.isSuccessful()) {
                    String successBody = "";
                    try {
                        if (response.body() != null) successBody = response.body().string();
                    } catch (Exception e) {
                        successBody = "could not read success body: " + e.getMessage();
                    }
                    android.util.Log.d("SaveCategory", "SUCCESS code=" + response.code() + " body=" + successBody);
                    Toast.makeText(ManageCategoryActivity.this, "Saved", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                } else {
                    String bodyText = "";
                    try {
                        if (response.errorBody() != null) bodyText = response.errorBody().string();
                    } catch (Exception e) {
                        bodyText = "could not read error body: " + e.getMessage();
                    }
                    android.util.Log.e("SaveCategory", "FAILED code=" + response.code() + " body=" + bodyText);
                    Toast.makeText(ManageCategoryActivity.this, "Failed to save category (" + response.code() + ")", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                android.util.Log.e("SaveCategory", "NETWORK FAILURE", t);
                Toast.makeText(ManageCategoryActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        };
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("Delete Category")
                .setMessage("Are you sure you want to delete this category? This cannot be undone.")
                .setPositiveButton("Delete", (dialog, which) -> deleteCategory())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteCategory() {
        android.util.Log.d("DeleteDebug", "Deleting categoryId=" + categoryId);

        loadingDialog.startLoadingDialog();
        apiService.deleteCategory(categoryId).enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                loadingDialog.dismissLoadingDialog();
                if (response.isSuccessful()) {
                    android.util.Log.d("DeleteCategory", "SUCCESS code=" + response.code());
                    Toast.makeText(ManageCategoryActivity.this, "Category deleted", Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK);
                    finish();
                } else {
                    String bodyText = "";
                    try {
                        if (response.errorBody() != null) bodyText = response.errorBody().string();
                    } catch (Exception e) {
                        bodyText = "could not read error body: " + e.getMessage();
                    }
                    android.util.Log.e("DeleteCategory", "FAILED code=" + response.code() + " body=" + bodyText);
                    Toast.makeText(ManageCategoryActivity.this, "Failed to delete category (" + response.code() + ")", Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                loadingDialog.dismissLoadingDialog();
                android.util.Log.e("DeleteCategory", "NETWORK FAILURE", t);
                Toast.makeText(ManageCategoryActivity.this, "Error: " + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private MultipartBody.Part uriToMultipart(Uri uri, String partName) {
        try {
            InputStream inputStream = getContentResolver().openInputStream(uri);
            File tempFile = new File(getCacheDir(), "upload_" + System.currentTimeMillis() + ".jpg");
            FileOutputStream outputStream = new FileOutputStream(tempFile);

            byte[] buffer = new byte[4096];
            int bytesRead;
            while (inputStream != null && (bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
            }
            outputStream.close();
            if (inputStream != null) inputStream.close();

            android.util.Log.d("UploadDebug", "tempFile path=" + tempFile.getAbsolutePath() + " size=" + tempFile.length() + " bytes, exists=" + tempFile.exists());

            RequestBody requestFile = RequestBody.create(MediaType.parse("image/*"), tempFile);
            MultipartBody.Part part = MultipartBody.Part.createFormData(partName, tempFile.getName(), requestFile);
            android.util.Log.d("UploadDebug", "MultipartBody.Part created, filename=" + tempFile.getName() + " partName=" + partName);
            return part;
        } catch (Exception e) {
            android.util.Log.e("UploadDebug", "Failed to process selected image", e);
            throw new RuntimeException("Failed to process selected image", e);
        }
    }
}