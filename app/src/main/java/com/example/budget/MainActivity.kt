package com.example.budget

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.navigation.findNavController
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.navigateUp
import androidx.navigation.ui.setupActionBarWithNavController
import androidx.navigation.ui.setupWithNavController
import com.example.budget.databinding.ActivityMainBinding
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appBarConfiguration: AppBarConfiguration

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val app = application as BudgetApplication
        runBlocking(Dispatchers.IO) {
            app.repository.initializeIfNeeded()
            app.repository.consolidateToSingleUser()
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)

        val navView: BottomNavigationView = binding.navView
        val navController = findNavController(R.id.nav_host_fragment_activity_main)
        // Вкладка «Добавить» ушла: форма открывается по кнопке «+».
        appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.navigation_transactions,
                R.id.navigation_lists
            )
        )
        setupActionBarWithNavController(navController, appBarConfiguration)
        navView.setupWithNavController(navController)
        // Кнопка «+» нужна только на главном экране: в «Справочниках» она означала бы другое.
        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.fab.visibility = if (destination.id == R.id.navigation_transactions) View.VISIBLE else View.GONE
        }

        binding.fab.setOnClickListener {
            if (navController.currentDestination?.id != R.id.navigation_add) {
                navController.navigate(R.id.navigation_add)
            }
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        if (!::appBarConfiguration.isInitialized) return super.onSupportNavigateUp()
        return try {
            val navController = findNavController(R.id.nav_host_fragment_activity_main)
            navController.navigateUp(appBarConfiguration) || super.onSupportNavigateUp()
        } catch (_: IllegalStateException) {
            super.onSupportNavigateUp()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_month_report -> {
                findNavController(R.id.nav_host_fragment_activity_main).navigate(R.id.navigation_month_report)
                true
            }
            R.id.action_backup -> {
                findNavController(R.id.nav_host_fragment_activity_main).navigate(R.id.navigation_backup)
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
}
