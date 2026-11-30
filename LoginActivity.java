package com.example.bakeryapp;

import androidx.appcompat.app.AppCompatActivity;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.widget.Toast;

import com.example.bakeryapp.databinding.ActivityLoginBinding;
import com.example.bakeryapp.sharedPrefrence.SessionManager;
import com.example.bakeryapp.utils.ApiService;
import com.example.bakeryapp.utils.RetrofitClient;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public class LoginActivity extends AppCompatActivity {

    private ActivityLoginBinding binding;

    private ApiService apiService;

    private SessionManager sessionManager;

    private LoadingDialog loadingDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Log.d("LoginResponse", "onCreate called");
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);

// If already logged in, go directly to MainActivity
        if (sessionManager.getToken() != null && !sessionManager.getToken().isEmpty()) {
            Intent intent = new Intent(LoginActivity.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }


        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            Log.d("LoginResponse", "Running on a pre-Marshmallow device");
        } else {
            Log.d("LoginResponse", "Running on Marshmallow or higher");
        }

        Log.d("LoginResponse", "Button Clicked");
        sessionManager=new SessionManager(this);
        loadingDialog=new LoadingDialog(LoginActivity.this);

        binding.btnLogin.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                String email = binding.email.getText().toString().trim();
                String password = binding.password.getText().toString().trim();
                Log.d("LoginResponse", "Button Clicked");
                if (email.isEmpty() || password.isEmpty()){
                    Toast.makeText(LoginActivity.this,"Enter Username and Password", Toast.LENGTH_SHORT).show();
                }
                else {
                    login(email, password);
                    loadingDialog.startLoadingDialog();
                }
            }
        });

        apiService = RetrofitClient.getApiService();

    }

    private void login(String email, String password) {
        Log.d("LoginResponse", "Login called");
        Call<ResponseBody> call = apiService.login(email, password);
        call.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(Call<ResponseBody> call, Response<ResponseBody> response) {
                Log.d("LoginResponse", "Response received");
                if (response.isSuccessful()) {
                    loadingDialog.dismissLoadingDialog();
                    try {
                        JSONObject jsonObject = new JSONObject(response.body().string());
//                        Toast.makeText(LoginActivity.this, jsonObject.toString(), Toast.LENGTH_LONG).show();

                        String token=jsonObject.getString("token");
                        sessionManager.saveToken(token);

                        // Log whether the token is saved in SharedPreferences
                        String savedToken = sessionManager.getToken();
                        if (savedToken != null) {
                            Log.d("TokenSaved", "Token saved successfully in SharedPreferences: " + savedToken);
                        } else {
                            Log.e("TokenSaved", "Failed to save token in SharedPreferences");
                        }
                        Intent intent = new Intent(LoginActivity.this, MainActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();

                    } catch (JSONException | IOException e) {
                        throw new RuntimeException(e);
                    }
                }
                else{
                    Toast.makeText(LoginActivity.this, "Incorrect credentials", Toast.LENGTH_LONG).show();
                    loadingDialog.dismissLoadingDialog();
                }
            }

            @Override
            public void onFailure(Call<ResponseBody> call, Throwable t) {
                Log.d("LoginResponse", "Response Failed",t);
                Toast.makeText(LoginActivity.this,"Loading Error", Toast.LENGTH_SHORT).show();
            }
        });
    }
}