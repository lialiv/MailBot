package com.example.mailbot.ui.screens.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Newspaper
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.mailbot.data.local.dao.CategoryCount

data class CategoryTile(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val count: Int,
    val sizeText: String,
    val actionLabel: String,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onCategoryClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val categoryCounts by viewModel.categoryCounts.collectAsStateWithLifecycle()
    val accountEmail by viewModel.accountEmail.collectAsStateWithLifecycle()

    // Map DB category counts to display tiles
    val tiles = buildTiles(categoryCounts)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("MailBot", style = MaterialTheme.typography.titleLarge)
                        if (accountEmail.isNotBlank()) {
                            Text(
                                text = accountEmail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onSettingsClick) {
                        Icon(Icons.Default.Settings, contentDescription = "Settings")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            Text(
                text = "Last synced: just now",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(tiles, key = { it.id }) { tile ->
                    CategoryCard(
                        tile = tile,
                        onClick = { onCategoryClick(tile.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    tile: CategoryTile,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = tile.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = "${tile.count}",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = tile.sizeText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = tile.actionLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

private fun buildTiles(categoryCounts: List<CategoryCount>): List<CategoryTile> {
    fun findCount(category: String) = categoryCounts.find { it.category == category }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1_073_741_824 -> "%.1f GB".format(bytes / 1_073_741_824.0)
        bytes >= 1_048_576 -> "%.0f MB".format(bytes / 1_048_576.0)
        bytes >= 1024 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }

    return listOf(
        CategoryTile(
            id = "PROMOTION",
            title = "Promotions",
            icon = Icons.Default.Campaign,
            count = findCount("PROMOTION")?.count ?: 0,
            sizeText = formatSize(findCount("PROMOTION")?.totalSize ?: 0),
            actionLabel = "Clean up",
        ),
        CategoryTile(
            id = "NEWSLETTER",
            title = "Newsletters",
            icon = Icons.Default.Newspaper,
            count = findCount("NEWSLETTER")?.count ?: 0,
            sizeText = formatSize(findCount("NEWSLETTER")?.totalSize ?: 0),
            actionLabel = "Clean up",
        ),
        CategoryTile(
            id = "LARGE",
            title = "Large Emails",
            icon = Icons.Default.AttachFile,
            count = 0, // Computed separately via getLargeEmails
            sizeText = "Over 5 MB",
            actionLabel = "Review",
        ),
        CategoryTile(
            id = "RECEIPT",
            title = "Receipts & Bills",
            icon = Icons.Default.Receipt,
            count = findCount("RECEIPT")?.count ?: 0,
            sizeText = formatSize(findCount("RECEIPT")?.totalSize ?: 0),
            actionLabel = "Review",
        ),
        CategoryTile(
            id = "UNANSWERED",
            title = "Unanswered",
            icon = Icons.Default.MarkEmailUnread,
            count = 0, // V1 feature
            sizeText = "Important",
            actionLabel = "Review",
        ),
        CategoryTile(
            id = "TOP_CONTACTS",
            title = "Top Contacts",
            icon = Icons.Default.Group,
            count = 0,
            sizeText = "",
            actionLabel = "View",
        ),
    )
}

@Preview(showBackground = true)
@Composable
private fun CategoryCardPreview() {
    CategoryCard(
        tile = CategoryTile(
            id = "PROMOTION",
            title = "Promotions",
            icon = Icons.Default.Campaign,
            count = 1247,
            sizeText = "2.1 GB",
            actionLabel = "Clean up",
        ),
        onClick = {},
    )
}
