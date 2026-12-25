package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.remote.DiyanetIlce
import com.example.data.remote.DiyanetSehir
import com.example.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiyanetDistrictPickerSheet(
    cities: List<DiyanetSehir>,
    districts: List<DiyanetIlce>,
    selectedCity: DiyanetSehir?,
    selectedDistrict: DiyanetIlce?,
    isLoading: Boolean,
    onCitySelected: (DiyanetSehir) -> Unit,
    onDistrictSelected: (DiyanetSehir, DiyanetIlce) -> Unit,
    onDismiss: () -> Unit
) {
    var citySearchQuery by remember { mutableStateOf("") }
    var districtSearchQuery by remember { mutableStateOf("") }

    var cityDropdownExpanded by remember { mutableStateOf(false) }
    var districtDropdownExpanded by remember { mutableStateOf(false) }

    var localSelectedCity by remember(selectedCity) { mutableStateOf(selectedCity) }
    var localSelectedDistrict by remember(selectedDistrict) { mutableStateOf(selectedDistrict) }

    val filteredCities = remember(cities, citySearchQuery) {
        if (citySearchQuery.isBlank()) cities
        else cities.filter { it.sehirAdi.contains(citySearchQuery, ignoreCase = true) }
    }

    val filteredDistricts = remember(districts, districtSearchQuery) {
        if (districtSearchQuery.isBlank()) districts
        else districts.filter { it.ilceAdi.contains(districtSearchQuery, ignoreCase = true) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            LiquidGlassSheetHeader {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationCity,
                                contentDescription = "Diyanet Konum",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Diyanet İl & İlçe Seçimi",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Diyanet İşleri Başkanlığı Resmi Takvimi",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_diyanet_sheet_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Kapat",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        modifier = Modifier.testTag("diyanet_district_picker_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp)
                .padding(bottom = 32.dp)
        ) {

            Spacer(modifier = Modifier.height(16.dp))

            // Explanation Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp))
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(18.dp)
                            .padding(top = 2.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Otomatik konum eşleştirme bulunamadığında veya farklı bir bölge için vakit almak istediğinizde Diyanet veritabanından il ve ilçenizi seçebilirsiniz. Seçilen ilçenin resmi 'Diyanet ID'si Room DB'ye kaydedilecektir.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 1. Şehir (İl) Dropdown
            Text(
                text = "1. İl (Şehir) Seçiniz",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))

            ExposedDropdownMenuBox(
                expanded = cityDropdownExpanded,
                onExpandedChange = { cityDropdownExpanded = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("city_dropdown_box")
            ) {
                OutlinedTextField(
                    value = if (cityDropdownExpanded) citySearchQuery else (localSelectedCity?.sehirAdi ?: ""),
                    onValueChange = {
                        citySearchQuery = it
                        cityDropdownExpanded = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = true)
                        .testTag("city_dropdown_field"),
                    placeholder = {
                        Text(
                            text = localSelectedCity?.sehirAdi ?: "İl arayın veya seçin...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = cityDropdownExpanded)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Place,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    shape = RoundedCornerShape(AppDimens.ChipRadius)
                )

                ExposedDropdownMenu(
                    expanded = cityDropdownExpanded,
                    onDismissRequest = {
                        cityDropdownExpanded = false
                        citySearchQuery = ""
                    },
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .heightIn(max = 240.dp)
                ) {
                    if (filteredCities.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("Sonuç bulunamadı", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = {}
                        )
                    } else {
                        filteredCities.forEach { city ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = city.sehirAdi,
                                            fontWeight = if (localSelectedCity?.sehirID == city.sehirID) FontWeight.Bold else FontWeight.Normal,
                                            color = if (localSelectedCity?.sehirID == city.sehirID) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "ID: ${city.sehirID}",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    localSelectedCity = city
                                    citySearchQuery = ""
                                    cityDropdownExpanded = false
                                    onCitySelected(city)
                                },
                                modifier = Modifier.testTag("city_item_${city.sehirID}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // 2. İlçe Dropdown
            Text(
                text = "2. İlçe Seçiniz (Diyanet ID Belirleme)",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))

            ExposedDropdownMenuBox(
                expanded = districtDropdownExpanded,
                onExpandedChange = {
                    if (localSelectedCity != null) districtDropdownExpanded = it
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("district_dropdown_box")
            ) {
                OutlinedTextField(
                    value = if (districtDropdownExpanded) districtSearchQuery else (localSelectedDistrict?.ilceAdi ?: ""),
                    onValueChange = {
                        districtSearchQuery = it
                        districtDropdownExpanded = true
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable, enabled = localSelectedCity != null)
                        .testTag("district_dropdown_field"),
                    placeholder = {
                        Text(
                            text = localSelectedDistrict?.ilceAdi ?: "İlçe arayın veya seçin...",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    enabled = localSelectedCity != null,
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = districtDropdownExpanded)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Domain,
                            contentDescription = null,
                            tint = if (localSelectedCity != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = MaterialTheme.colorScheme.onSurface,
                        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                        disabledTextColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.05f),
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    ),
                    shape = RoundedCornerShape(AppDimens.ChipRadius)
                )

                ExposedDropdownMenu(
                    expanded = districtDropdownExpanded,
                    onDismissRequest = {
                        districtDropdownExpanded = false
                        districtSearchQuery = ""
                    },
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                        .heightIn(max = 240.dp)
                ) {
                    if (districts.isEmpty() && isLoading) {
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("İlçeler yükleniyor...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            onClick = {}
                        )
                    } else if (filteredDistricts.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("İlçe bulunamadı", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            onClick = {}
                        )
                    } else {
                        filteredDistricts.forEach { district ->
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = district.ilceAdi,
                                            fontWeight = if (localSelectedDistrict?.ilceID == district.ilceID) FontWeight.Bold else FontWeight.Normal,
                                            color = if (localSelectedDistrict?.ilceID == district.ilceID) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                        )
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(AppDimens.SmallRadius))
                                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f))
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "ID: ${district.ilceID}",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    localSelectedDistrict = district
                                    districtSearchQuery = ""
                                    districtDropdownExpanded = false
                                },
                                modifier = Modifier.testTag("district_item_${district.ilceID}")
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Summary Card (Shows Diyanet ID and Confirmation)
            val selectedCitySnapshot = localSelectedCity
            val selectedDistrictSnapshot = localSelectedDistrict
            if (selectedCitySnapshot != null && selectedDistrictSnapshot != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                        .padding(16.dp)
                        .testTag("diyanet_selection_summary_card")
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Seçilen Diyanet Bölgesi",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(AppDimens.SmallRadius))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f))
                                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(AppDimens.SmallRadius))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = "Diyanet ID: ${selectedDistrictSnapshot.ilceID}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "${selectedCitySnapshot.sehirAdi} - ${selectedDistrictSnapshot.ilceAdi}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp).padding(top = 2.dp)
                                )
                                Text(
                                    text = "Hesaplama Metodu: Diyanet İşleri Başkanlığı (18° İmsak, 17° Yatsı)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp).padding(top = 2.dp)
                                )
                                Text(
                                    text = "30 Günlük resmi takvim doğrudan Diyanet ID (${selectedDistrictSnapshot.ilceID}) kullanılarak Room DB'ye kaydedilecektir.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }

            // Confirm & Save Button
            Button(
                onClick = {
                    val city = localSelectedCity
                    val district = localSelectedDistrict
                    if (city != null && district != null) {
                        onDistrictSelected(city, district)
                    }
                },
                enabled = localSelectedCity != null && localSelectedDistrict != null && !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("confirm_diyanet_selection_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                    contentColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                ),
                shape = CircleShape
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Vakitler İndiriliyor...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Diyanet Vakitlerini İndir ve Kaydet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
