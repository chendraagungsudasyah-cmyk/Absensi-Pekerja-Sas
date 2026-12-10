package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.util.ProfileImageUtils

@Composable
fun WorkerTopHeader(
    modifier: Modifier = Modifier,
    workerName: String,
    workerRole: String,
    employeeId: String,
    pageTitle: String,
    profilePhotoBase64: String? = null,
    onOpenHistory: (() -> Unit)? = null,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit
) {
    val profileBitmap = remember(profilePhotoBase64) {
        ProfileImageUtils.decodeBase64ToBitmap(profilePhotoBase64)
    }

    // Modern multi-stop gradient from rich corporate blue to crisp white
    val blueToWhiteGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFF003D73), // 0%: Deep Royal Blue (status bar)
            Color(0xFF015AAA), // 25%: Corporate Signature Blue
            Color(0xFF0284C7), // 50%: Vibrant Sky Ocean Blue
            Color(0xFF38BDF8), // 70%: Bright Cerulean Blue
            Color(0xFFBAE6FD), // 85%: Soft Ice Blue
            Color(0xFFF0F9FF), // 94%: Frosted White
            Color(0xFFFFFFFF)  // 100%: Pure Crisp White
        )
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp),
        shadowElevation = 6.dp,
        color = Color.Transparent
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(blueToWhiteGradient)
        ) {
            // Ambient decorative glow accents for high-end aesthetic depth
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .offset(x = (-30).dp, y = (-20).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.18f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .align(Alignment.TopEnd)
                    .offset(x = 50.dp, y = (-30).dp)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF7DD3FC).copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    // Left: Worker Profile Photo & Identity
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        if (profileBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .shadow(4.dp, CircleShape)
                                    .border(2.dp, Color.White, CircleShape)
                                    .clip(CircleShape)
                                    .testTag("header_profile_photo")
                            ) {
                                Image(
                                    bitmap = profileBitmap.asImageBitmap(),
                                    contentDescription = "Foto Profil Petugas",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .shadow(4.dp, RoundedCornerShape(14.dp))
                                    .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White),
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.logo_saspark),
                                    contentDescription = "SAS Logo",
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = workerName.ifEmpty { employeeId },
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    color = Color.White.copy(alpha = 0.25f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = employeeId,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "• $workerRole",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFFE0F2FE),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Right: Action Buttons in modern frosted-white capsules
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (onOpenHistory != null) {
                            Surface(
                                onClick = onOpenHistory,
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.92f),
                                border = BorderStroke(1.dp, Color.White),
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .size(38.dp)
                                    .testTag("top_history_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = "Riwayat 7 Hari",
                                        tint = Color(0xFF015AAA),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = onOpenSettings,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color.White),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("settings_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Settings,
                                    contentDescription = "Pengaturan",
                                    tint = Color(0xFF1E293B),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = onLogout,
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color.White),
                            shadowElevation = 3.dp,
                            modifier = Modifier
                                .size(38.dp)
                                .testTag("logout_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = "Keluar",
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
