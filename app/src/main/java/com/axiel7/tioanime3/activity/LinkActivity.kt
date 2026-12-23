package com.axiel7.tioanime3.activity

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import androidx.core.app.TaskStackBuilder
import com.axiel7.tioanime3.MyApplication
import com.axiel7.tioanime3.activity.ui.details.DetailsActivity

/**
 * Entry point for anime links. Puts DetailsActivity in the app's own task:
 * - App already open: on top of what the user had, so Back returns to the previous screen.
 * - Cold start: on top of MainActivity, so Back goes to the main screen instead of leaving the app.
 */
class LinkActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val details = Intent(this, DetailsActivity::class.java).setData(intent.data)
        if (MyApplication.openActivities > 0) {
            startActivity(details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            TaskStackBuilder.create(this)
                .addNextIntent(Intent(this, MainActivity::class.java))
                .addNextIntent(details)
                .startActivities()
        }
        finish()
    }
}
