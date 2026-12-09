package com.example.cineone.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.cineone.ui.theme.CineOnPrimary
import com.example.cineone.ui.theme.CineRedPrimary
import com.example.cineone.ui.theme.CineSurfaceCard
import com.example.cineone.ui.theme.CineTextGray
import com.example.cineone.ui.theme.CineTextWhite

@Composable
fun MissingHomeLocationDialog(
    onDismiss: () -> Unit,
    onAddHomeAddress: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CineSurfaceCard,
        shape = RoundedCornerShape(16.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CineRedPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = CineRedPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        },
        title = {
            Text(
                text = "Chưa có địa chỉ nhà",
                color = CineTextWhite,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Text(
                text = "Bạn chưa cài đặt địa chỉ nhà trong hồ sơ cá nhân. Vui lòng thêm địa chỉ nhà để tìm các rạp chiếu gần nhà bạn nhất.",
                color = CineTextGray,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        },
        confirmButton = {
            Button(
                onClick = onAddHomeAddress,
                colors = ButtonDefaults.buttonColors(containerColor = CineRedPrimary),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = "Thêm địa chỉ nhà",
                    color = CineOnPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(
                    text = "Để sau",
                    color = CineTextGray,
                    fontSize = 13.sp
                )
            }
        }
    )
}
