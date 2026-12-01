package com.cornellappdev.android.eatery.ui.components.upcoming

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color.Companion.Green
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cornellappdev.android.eatery.R
import com.cornellappdev.android.eatery.data.models.EateryStatus
import com.cornellappdev.android.eatery.data.models.MenuItem
import com.cornellappdev.android.eatery.ui.components.general.FavoriteIcon
import com.cornellappdev.android.eatery.ui.components.general.MenuCategoryViewState
import com.cornellappdev.android.eatery.ui.components.general.MenuItemViewState
import com.cornellappdev.android.eatery.ui.theme.EateryBlueTypography
import com.cornellappdev.android.eatery.ui.theme.currentColors
import com.cornellappdev.android.eatery.util.DualModePreview
import com.cornellappdev.android.eatery.util.EateryPreview


data class MenuCardViewState(
    val eateryId: Int,
    val menu: List<MenuCategoryViewState>,
    val name: String,
    val eateryHours: EateryHours?,
    val eateryStatus: EateryStatus?,
)

data class EateryHours(
    val startTime: String,
    val endTime: String,
)

@Composable
fun MenuCard(
    menuCardViewState: MenuCardViewState,
    onEateryCardContract: () -> Unit = {},
    selectEatery: (eateryId: Int) -> Unit = {},
) = with(menuCardViewState) {
    var openDropdown by remember { mutableStateOf(false) }

    Card(
        elevation = CardDefaults.cardElevation(defaultElevation = 5.dp),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = currentColors.accentPrimary),
        modifier = Modifier.clickable {
            openDropdown = !openDropdown
            if (!openDropdown) onEateryCardContract()
        }
    ) {
        Column(modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 5.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name, style = EateryBlueTypography.h5,
                        color = currentColors.textPrimary
                    )

                    Row {
                        eateryStatus?.let {
                            Text(
                                text = it.statusText,
                                style = EateryBlueTypography.subtitle2,
                                color = it.statusColor
                            )
                            Text(
                                text = " ${stringResource(R.string.bullet_separator)} ",
                                style = EateryBlueTypography.subtitle2,
                                color = currentColors.textSecondary
                            )
                        }
                        eateryHours?.let {
                            Text(
                                modifier = Modifier.padding(bottom = 8.dp),
                                text = stringResource(
                                    R.string.menu_time_range,
                                    it.startTime,
                                    it.endTime
                                ),
                                style = EateryBlueTypography.subtitle2,
                                color = currentColors.textSecondary
                            )
                        }
                    }
                }

                Icon(
                    imageVector = if (!openDropdown) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                    contentDescription = stringResource(R.string.a11y_expand_menu),
                    tint = currentColors.textPrimary,
                    modifier = Modifier
                        .padding(start = 8.dp, top = 10.dp, end = 20.dp)
                        .size(24.dp)
                )
            }

            Column(
                modifier = Modifier
                    .animateContentSize(tween(250))
                    .fillMaxWidth()
            ) {
                if (openDropdown) {
                    Spacer(
                        modifier = Modifier
                            .padding(end = 12.dp, bottom = 8.dp)
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(currentColors.backgroundDefault, CircleShape)
                    )
                    Box(modifier = Modifier.padding(end = 12.dp)) {
                        EateryDetails(
                            selectEatery = { selectEatery(eateryId) },
                            menu = menu,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EateryDetails(
    selectEatery: () -> Unit,
    menu: List<MenuCategoryViewState>
) {
    Column {
        EateryEventMenu(menu)
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = currentColors.backgroundDefault),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 8.dp)
                .clickable { selectEatery() }
        ) {
            Row(
                modifier = Modifier.padding(
                    start = 12.dp,
                    end = 12.dp,
                    top = 10.dp,
                    bottom = 10.dp
                ),
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_eatery),
                    contentDescription = null,
                    tint = currentColors.textPrimary
                )
                Text(
                    text = stringResource(R.string.view_eatery_details),
                    color = currentColors.textPrimary,
                    modifier = Modifier.padding(start = 8.dp),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun EateryEventMenu(menu: List<MenuCategoryViewState>) {
    Row(
        modifier = Modifier
            .padding(end = 16.dp)
            .wrapContentHeight(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            menu.forEach { category ->
                Text(
                    text = category.category,
                    style = EateryBlueTypography.h5,
                    color = currentColors.textPrimary,
                    modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    category.items.forEach { item ->
                        MenuItemDisplay(item = item)
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItemDisplay(item: MenuItemViewState) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.item.name ?: stringResource(R.string.unknown_item),
            style = EateryBlueTypography.caption,
            color = currentColors.textSecondary,
            fontWeight = FontWeight.Normal
        )
        if (item.isFavorite) {
            FavoriteIcon(true, modifier = Modifier.requiredSize(18.dp))
        }
    }
}

@DualModePreview
@Composable
private fun MenuCardPreview() = EateryPreview {
    MenuCard(
        menuCardViewState = MenuCardViewState(
            eateryId = 1,
            name = "North Star",
            eateryHours = EateryHours(startTime = "11:00 AM", endTime = "2:30 PM"),
            eateryStatus = EateryStatus(statusText = "Open", statusColor = Green),
            menu = listOf(
                MenuCategoryViewState(
                    category = "Lunch",
                    items = listOf(
                        MenuItemViewState(
                            isFavorite = true,
                            item = MenuItem(name = "Chicken Tikka Masala")
                        ),
                        MenuItemViewState(
                            isFavorite = false,
                            item = MenuItem(name = "Roasted Vegetables")
                        )
                    )
                ),
                MenuCategoryViewState(
                    category = "Dessert",
                    items = listOf(
                        MenuItemViewState(
                            isFavorite = false,
                            item = MenuItem(name = "Chocolate Chip Cookie")
                        )
                    )
                )
            )
        )
    )
}

