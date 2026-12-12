package com.shiguang.study.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shiguang.study.data.Reward
import com.shiguang.study.data.Rules
import com.shiguang.study.ui.PageTitle
import com.shiguang.study.ui.SectionCard
import com.shiguang.study.ui.StatTile
import com.shiguang.study.ui.StudyViewModel

private val PET_LINES = listOf(
    "拾拾蹭了蹭你的手：今天也一起进步吧。",
    "拾拾伸了个懒腰：休息一下，再学一道。",
    "拾拾带来一片小叶子，送给努力的你。",
)

@Composable
fun PetScreen(viewModel: StudyViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val growth = Rules.growth(state)
    val level = Rules.petLevel(growth)
    val points = Rules.points(state)
    var pendingRedeem by remember { mutableStateOf<Reward?>(null) }
    var newName by remember { mutableStateOf("") }
    var newCost by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PageTitle("成长小伙伴", "小狐狸拾拾 · ${Rules.petTitle(level)}")

        SectionCard("等级 $level") {
            LinearProgressIndicator(
                progress = { ((growth % 50) / 50).toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                text = "成长值 ${growth.toInt()} · 再得 ${50 - (growth % 50).toInt()} 成长值升到下一级",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { viewModel.say(PET_LINES.random()) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("和拾拾打招呼") }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            StatTile("可用积分", "${points.toInt()}", "兑换奖励用", Modifier.weight(1f))
            StatTile("成长值", "${growth.toInt()}", "只增不减", Modifier.weight(1f))
        }

        SectionCard("奖励兑换") {
            state.rewards.forEach { reward ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(reward.name, style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "${reward.cost} 积分",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(
                        onClick = { pendingRedeem = reward },
                        enabled = points >= reward.cost,
                    ) { Text("兑换") }
                    IconButton(onClick = { viewModel.deleteReward(reward.id) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "删除奖励")
                    }
                }
            }

            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("新奖励名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = newCost,
                onValueChange = { newCost = it.filter(Char::isDigit) },
                label = { Text("所需积分（1–10000）") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedButton(
                onClick = {
                    if (viewModel.addReward(newName, newCost.toIntOrNull() ?: 0)) {
                        newName = ""
                        newCost = ""
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("添加奖励") }
        }

        SectionCard("兑换记录") {
            val history = state.redemptions.takeLast(10).reversed()
            if (history.isEmpty()) {
                Text("还没有兑换记录。", style = MaterialTheme.typography.bodyMedium)
            } else {
                history.forEach { redemption ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(redemption.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${redemption.date} · ${redemption.cost.toInt()} 积分",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回") }
    }

    pendingRedeem?.let { reward ->
        AlertDialog(
            onDismissRequest = { pendingRedeem = null },
            title = { Text("兑现这份小开心？") },
            text = { Text("「${reward.name}」将消耗 ${reward.cost} 积分。成长值不会减少。") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.redeem(reward.id)
                    pendingRedeem = null
                }) { Text("兑换") }
            },
            dismissButton = { TextButton(onClick = { pendingRedeem = null }) { Text("取消") } },
        )
    }
}
