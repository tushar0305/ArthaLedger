package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CompareArrows
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryGroupType
import com.example.data.model.CategoryRule
import com.example.data.model.FinanceCategory
import com.example.ui.components.ArthaBottomSheet
import com.example.ui.components.ArthaGroupedSurface
import com.example.ui.components.ArthaHairlineDivider
import com.example.ui.components.ArthaSectionLabel
import com.example.ui.components.ArthaSegmentedControl
import com.example.ui.components.HorizontalChipPicker
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalFinanceColors

private val categoryIconPalette: List<Pair<String, ImageVector>> = listOf(
    "restaurant" to Icons.Rounded.Restaurant,
    "shopping_cart" to Icons.Rounded.ShoppingCart,
    "shopping_bag" to Icons.Rounded.ShoppingBag,
    "directions_car" to Icons.Rounded.DirectionsCar,
    "local_gas_station" to Icons.Rounded.LocalGasStation,
    "home" to Icons.Rounded.Home,
    "bolt" to Icons.Rounded.Bolt,
    "movie" to Icons.Rounded.Movie,
    "medical_services" to Icons.Rounded.MedicalServices,
    "flight" to Icons.Rounded.Flight,
    "school" to Icons.Rounded.School,
    "subscriptions" to Icons.Rounded.Subscriptions,
    "spa" to Icons.Rounded.Spa,
    "work" to Icons.Rounded.Work,
    "percent" to Icons.Rounded.Percent,
    "payments" to Icons.Rounded.Payments,
    "storefront" to Icons.Rounded.Storefront,
    "savings" to Icons.Rounded.Savings,
    "replay" to Icons.Rounded.Replay,
    "laptop" to Icons.Rounded.Laptop,
    "trending_up" to Icons.AutoMirrored.Rounded.TrendingUp,
    "account_balance_wallet" to Icons.Rounded.AccountBalanceWallet,
    "swap_horiz" to Icons.Rounded.SwapHoriz,
    "account_balance" to Icons.Rounded.AccountBalance,
    "credit_score" to Icons.Rounded.CreditScore,
    "credit_card" to Icons.Rounded.CreditCard,
    "show_chart" to Icons.Rounded.ShowChart,
    "atm" to Icons.Rounded.LocalAtm,
    "compare_arrows" to Icons.Rounded.CompareArrows,
    "category" to Icons.Rounded.Category
)

private val categoryColorSwatches = listOf(
    "#0F766E", "#059669", "#15803D", "#0284C7", "#2563EB",
    "#4F46E5", "#7C3AED", "#DB2777", "#DC2626", "#D97706", "#EA580C", "#475569"
)

fun categoryIconForKey(key: String): ImageVector =
    categoryIconPalette.firstOrNull { it.first == key }?.second ?: Icons.Rounded.Category

fun parseHexColorOrDefault(hex: String, fallback: Color): Color {
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val value = cleaned.toLong(16)
        when (cleaned.length) {
            6 -> Color((0xFF000000L or value).toInt())
            8 -> Color(value.toInt())
            else -> fallback
        }
    } catch (_: Exception) {
        fallback
    }
}

@Composable
fun CategoryManagerSection(
    categories: List<FinanceCategory>,
    rules: List<CategoryRule>,
    onSaveCategory: (
        existingId: String?,
        name: String,
        groupType: CategoryGroupType,
        iconKey: String,
        colorHex: String,
        subcategories: List<String>,
        isDefault: Boolean,
        archived: Boolean,
        sortOrder: Long
    ) -> Unit,
    onArchiveOrDeleteCategory: (FinanceCategory) -> Unit,
    onSaveRule: (keyword: String, category: String, txDirection: String, subcategory: String?, matchField: String) -> Unit,
    onDeleteRule: (String) -> Unit
) {
    val groups = CategoryGroupType.entries
    var selectedGroupIndex by remember { mutableIntStateOf(0) }
    val selectedGroup = groups[selectedGroupIndex]
    var showArchived by remember { mutableStateOf(false) }

    var editingCategory by remember { mutableStateOf<FinanceCategory?>(null) }
    var showCreateCategorySheet by remember { mutableStateOf(false) }
    var showCreateRuleSheet by remember { mutableStateOf(false) }

    val visibleCategories = remember(categories, selectedGroup, showArchived) {
        categories.filter {
            it.groupType == selectedGroup.name && (showArchived || !it.archived)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ArthaSectionLabel(
            title = "Category System",
            actionLabel = "+ New Category",
            onAction = { showCreateCategorySheet = true }
        )

        ArthaSegmentedControl(
            items = listOf("Expenses", "Income", "Activities"),
            selectedIndex = selectedGroupIndex,
            onSelect = { selectedGroupIndex = it },
            testTagPrefix = "category_group_tab"
        )

        ArthaGroupedSurface {
            if (visibleCategories.isEmpty()) {
                Text(
                    text = "No categories in this group. Tap + New Category to add one.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            } else {
                visibleCategories.forEachIndexed { index, cat ->
                    val swatchColor = parseHexColorOrDefault(cat.colorHex, MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingCategory = cat }
                            .defaultMinSize(minHeight = 60.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(swatchColor.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = categoryIconForKey(cat.iconKey),
                                contentDescription = null,
                                tint = swatchColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!cat.isDefault) {
                                    StatusPill(
                                        label = "Custom",
                                        containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                        textColor = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (cat.archived) {
                                    StatusPill(
                                        label = "Archived",
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                        textColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (cat.subcategories.isNotEmpty()) {
                                Text(
                                    text = cat.subcategories.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = { editingCategory = cat },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit ${cat.name}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onArchiveOrDeleteCategory(cat) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    !cat.isDefault -> Icons.Rounded.Delete
                                    cat.archived -> Icons.Rounded.Unarchive
                                    else -> Icons.Rounded.Archive
                                },
                                contentDescription = if (cat.isDefault) "Archive or restore ${cat.name}" else "Delete ${cat.name}",
                                tint = if (!cat.isDefault) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (index < visibleCategories.lastIndex) {
                        ArthaHairlineDivider(insetStart = 66.dp)
                    }
                }
            }
        }

        val archivedCount = categories.count { it.groupType == selectedGroup.name && it.archived }
        if (archivedCount > 0) {
            OutlinedButton(
                onClick = { showArchived = !showArchived },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showArchived) "Hide Archived ($archivedCount)" else "Show Archived ($archivedCount)")
            }
        }

        Spacer(Modifier.height(4.dp))

        ArthaSectionLabel(
            title = "Automatic Merchant & Keyword Rules",
            actionLabel = "+ Add Rule",
            onAction = { showCreateRuleSheet = true }
        )

        ArthaGroupedSurface {
            if (rules.isEmpty()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "No automatic categorization rules yet",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "Create merchant rules (e.g. \"amazon\" → Electronics) or check \"Always categorize\" when reviewing SMS transactions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                rules.forEachIndexed { idx, rule ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 58.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "\"${rule.keyword}\" → ${rule.category}",
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(rule.txDirection.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() })
                                    if (!rule.subcategory.isNullOrBlank()) append(" · ${rule.subcategory}")
                                    append(" · Applied ${rule.matchCount}×")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { onDeleteRule(rule.id) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete rule ${rule.keyword}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < rules.lastIndex) {
                        ArthaHairlineDivider(insetStart = 44.dp)
                    }
                }
            }
        }
    }

    if (showCreateCategorySheet || editingCategory != null) {
        CategoryEditorSheet(
            existing = editingCategory,
            defaultGroup = selectedGroup,
            onDismiss = {
                showCreateCategorySheet = false
                editingCategory = null
            },
            onSave = { id, name, group, icon, color, subs, isDef, archived, order ->
                onSaveCategory(id, name, group, icon, color, subs, isDef, archived, order)
                showCreateCategorySheet = false
                editingCategory = null
            }
        )
    }

    if (showCreateRuleSheet) {
        AddCategoryRuleSheet(
            categories = categories.filter { !it.archived },
            onDismiss = { showCreateRuleSheet = false },
            onSave = { kw, cat, dir, sub, field ->
                onSaveRule(kw, cat, dir, sub, field)
                showCreateRuleSheet = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryEditorSheet(
    existing: FinanceCategory?,
    defaultGroup: CategoryGroupType,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        name: String,
        groupType: CategoryGroupType,
        iconKey: String,
        colorHex: String,
        subcategories: List<String>,
        isDefault: Boolean,
        archived: Boolean,
        sortOrder: Long
    ) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var group by remember {
        mutableStateOf(existing?.let { CategoryGroupType.fromRaw(it.groupType) } ?: defaultGroup)
    }
    var iconKey by remember { mutableStateOf(existing?.iconKey ?: "category") }
    var colorHex by remember { mutableStateOf(existing?.colorHex ?: "#0F766E") }
    var subcategoriesText by remember { mutableStateOf(existing?.subcategories?.joinToString(", ").orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = if (existing == null) "Create Custom Category" else "Edit Category",
        subtitle = "Available immediately across SMS auto-tracking, manual entry, and reports",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it; errorMsg = null },
            label = { Text("Category Name *") },
            placeholder = { Text("e.g. Electronics, Pets, Side Business") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("category_name_input")
        )

        Text("Group", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = CategoryGroupType.entries,
            selected = group,
            labelOf = { it.label },
            onSelect = { group = it }
        )

        Text("Color", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            categoryColorSwatches.forEach { hex ->
                val c = parseHexColorOrDefault(hex, MaterialTheme.colorScheme.primary)
                val selected = hex.equals(colorHex, ignoreCase = true)
                Surface(
                    shape = CircleShape,
                    color = c,
                    border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.onSurface) else null,
                    modifier = Modifier
                        .size(34.dp)
                        .clickable { colorHex = hex }
                ) {}
            }
        }

        Text("Icon", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val previewColor = parseHexColorOrDefault(colorHex, MaterialTheme.colorScheme.primary)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categoryIconPalette.take(18).forEach { (key, icon) ->
                val selected = key == iconKey
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) previewColor.copy(alpha = 0.16f) else LocalFinanceColors.current.surfaceSubtle,
                    border = BorderStroke(
                        if (selected) 1.dp else 0.5.dp,
                        if (selected) previewColor else LocalFinanceColors.current.hairline
                    ),
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { iconKey = key }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = icon,
                            contentDescription = key,
                            tint = if (selected) previewColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        OutlinedTextField(
            value = subcategoriesText,
            onValueChange = { subcategoriesText = it },
            label = { Text("Subcategories (comma-separated, optional)") },
            placeholder = { Text("e.g. Laptops, Accessories, Audio") },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth()
        )

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val trimmed = name.trim()
                if (trimmed.isEmpty()) {
                    errorMsg = "Please enter a category name."
                    return@Button
                }
                val subs = subcategoriesText.split(",").map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                onSave(
                    existing?.id,
                    trimmed,
                    group,
                    iconKey,
                    colorHex,
                    subs,
                    existing?.isDefault ?: false,
                    existing?.archived ?: false,
                    existing?.sortOrder ?: 100L
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_category_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (existing == null) "Create Category" else "Save Changes")
        }
    }
}

@Composable
private fun AddCategoryRuleSheet(
    categories: List<FinanceCategory>,
    onDismiss: () -> Unit,
    onSave: (keyword: String, category: String, txDirection: String, subcategory: String?, matchField: String) -> Unit
) {
    var keyword by remember { mutableStateOf("") }
    var group by remember { mutableStateOf(CategoryGroupType.EXPENSE) }
    val catsForGroup = remember(categories, group) {
        categories.filter { it.groupType == group.name }.ifEmpty { categories }
    }
    var selectedCategory by remember(group) { mutableStateOf(catsForGroup.firstOrNull()?.name ?: "Other Expenses") }
    var matchField by remember { mutableStateOf("MERCHANT") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ArthaBottomSheet(
        title = "Create Automatic Rule",
        subtitle = "User rules always take highest priority during SMS and transaction categorization",
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = keyword,
            onValueChange = { keyword = it; errorMsg = null },
            label = { Text("Merchant or Keyword *") },
            placeholder = { Text("e.g. amazon, swiggy, bescom, rent") },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("rule_keyword_input")
        )

        Text("Applies To", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = CategoryGroupType.entries,
            selected = group,
            labelOf = { it.label },
            onSelect = { group = it }
        )

        Text("Match Field", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = listOf("MERCHANT", "ANY", "DESCRIPTION"),
            selected = matchField,
            labelOf = {
                when (it) {
                    "MERCHANT" -> "Merchant Name"
                    "DESCRIPTION" -> "SMS / Notes Text"
                    else -> "Merchant or Text"
                }
            },
            onSelect = { matchField = it }
        )

        Text("Assign Category", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HorizontalChipPicker(
            items = catsForGroup.map { it.name },
            selected = selectedCategory,
            labelOf = { it },
            onSelect = { selectedCategory = it }
        )

        if (errorMsg != null) {
            Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                val kw = keyword.trim()
                if (kw.length < 2) {
                    errorMsg = "Enter at least 2 characters for the keyword."
                    return@Button
                }
                onSave(kw, selectedCategory, group.name, null, matchField)
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("save_rule_button")
        ) {
            Text("Save Categorization Rule")
        }
    }
}
