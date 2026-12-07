package com.example.storyverse;

import android.os.Bundle;
import android.view.View;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.constraintlayout.widget.ConstraintSet;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.example.storyverse.data.remote.firebase.RealtimeCatalogSyncManager;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.firebase.auth.FirebaseAuth;

public class MainActivity extends AppCompatActivity {

    private static boolean processInitialized;

    public static final String SETTINGS_PREFS = "storyverse_settings";
    public static final String KEY_DARK_MODE = "dark_mode_enabled";
    public static final String KEY_NOTIFICATION = "notification_enabled";

    private RealtimeCatalogSyncManager syncManager;

    private NavController navController;
    private BottomNavigationView bottomNavigationView;
    private View navHost;
    private ConstraintLayout rootLayout;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        applySavedTheme();

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_main);

        syncManager = new RealtimeCatalogSyncManager(
                getApplicationContext()
        );

        rootLayout = findViewById(R.id.main);
        navHost = findViewById(R.id.nav_host_fragment);
        bottomNavigationView = findViewById(R.id.bottom_navigation);

        boolean firstActivityInProcess = !processInitialized;
        processInitialized = true;
        setupNavigation(firstActivityInProcess);
        setupWindowInsets();
    }

    private void applySavedTheme() {
        boolean darkMode = getSharedPreferences(
                SETTINGS_PREFS,
                MODE_PRIVATE
        ).getBoolean(KEY_DARK_MODE, false);

        AppCompatDelegate.setDefaultNightMode(
                darkMode
                        ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_NO
        );
    }

    private void setupNavigation(boolean firstActivityInProcess) {
        NavHostFragment navHostFragment =
                (NavHostFragment) getSupportFragmentManager()
                        .findFragmentById(R.id.nav_host_fragment);

        if (navHostFragment == null) {
            return;
        }

        navController = navHostFragment.getNavController();

        NavigationUI.setupWithNavController(
                bottomNavigationView,
                navController
        );

        navController.addOnDestinationChangedListener(
                (controller, destination, arguments) ->
                        updateBottomNavigation(destination)
        );

        int currentDestinationId = navController.getCurrentDestination() == null
                ? View.NO_ID : navController.getCurrentDestination().getId();
        boolean authenticated = FirebaseAuth.getInstance().getCurrentUser() != null;

        if (authenticated && currentDestinationId == R.id.loginFragment) {
            navController.navigate(
                    R.id.action_loginFragment_to_homeFragment2,
                    null,
                    new androidx.navigation.NavOptions.Builder()
                            .setPopUpTo(R.id.loginFragment, true)
                            .build()
            );
        } else if (!authenticated
                && firstActivityInProcess
                && currentDestinationId != R.id.loginFragment) {
            // Navigation may restore a previously saved Home/Reader destination.
            // A new process without Firebase auth must always begin at Login.
            navController.navigate(
                    R.id.loginFragment,
                    null,
                    new androidx.navigation.NavOptions.Builder()
                            .setPopUpTo(R.id.nav_graph, false)
                            .setLaunchSingleTop(true)
                            .build()
            );
        }

        updateBottomNavigation(navController.getCurrentDestination());
    }

    private void updateBottomNavigation(NavDestination destination) {
        if (destination == null) {
            return;
        }

        int destinationId = destination.getId();

        boolean showBottomNavigation =
                destinationId == R.id.homeFragment2
                        || destinationId == R.id.exploreFragment
                        || destinationId == R.id.libraryFragment
                        || destinationId == R.id.profileFragment;

        bottomNavigationView.setVisibility(
                showBottomNavigation ? View.VISIBLE : View.GONE
        );

        ConstraintSet constraintSet = new ConstraintSet();
        constraintSet.clone(rootLayout);

        constraintSet.clear(
                R.id.nav_host_fragment,
                ConstraintSet.BOTTOM
        );

        if (showBottomNavigation) {
            constraintSet.connect(
                    R.id.nav_host_fragment,
                    ConstraintSet.BOTTOM,
                    R.id.bottom_navigation,
                    ConstraintSet.TOP
            );
        } else {
            constraintSet.connect(
                    R.id.nav_host_fragment,
                    ConstraintSet.BOTTOM,
                    ConstraintSet.PARENT_ID,
                    ConstraintSet.BOTTOM
            );
        }

        constraintSet.applyTo(rootLayout);
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(
                rootLayout,
                (view, windowInsets) -> {

                    Insets systemBars = windowInsets.getInsets(
                            WindowInsetsCompat.Type.systemBars()
                    );
                    Insets ime = windowInsets.getInsets(
                            WindowInsetsCompat.Type.ime()
                    );

                    boolean bottomNavVisible =
                            bottomNavigationView.getVisibility() == View.VISIBLE;
                    int bottomInset;
                    if (!bottomNavVisible) {
                        bottomInset = Math.max(systemBars.bottom, ime.bottom);
                    } else if (ime.bottom > 0) {
                        int navHeight = bottomNavigationView.getHeight();
                        bottomInset = Math.max(0, ime.bottom - navHeight);
                    } else {
                        bottomInset = 0;
                    }

                    navHost.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            bottomInset
                    );

                    bottomNavigationView.setPadding(
                            bottomNavigationView.getPaddingLeft(),
                            bottomNavigationView.getPaddingTop(),
                            bottomNavigationView.getPaddingRight(),
                            systemBars.bottom
                    );

                    return windowInsets;
                }
        );
    }

    @Override
    protected void onStart() {
        super.onStart();

        if (syncManager != null) {
            syncManager.start();
        }
    }

    @Override
    protected void onStop() {
        if (syncManager != null) {
            syncManager.stop();
        }

        super.onStop();
    }

    @Override
    protected void onDestroy() {
        if (syncManager != null) {
            syncManager.shutdown();
            syncManager = null;
        }

        if (isFinishing()) {
            processInitialized = false;
        }

        super.onDestroy();
    }
}
