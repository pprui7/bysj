<script setup lang="ts">
defineProps<{ large?: boolean }>()
</script>

<template>
  <div class="concept-art" :class="{ large }" aria-hidden="true">
    <div class="orbit orbit-one"></div><div class="orbit orbit-two"></div>
    <span class="concept-node node-one">01 <b>理解</b></span>
    <span class="concept-node node-two">02 <b>连接</b></span>
    <div class="concept-core"><span>C<span>·</span></span><small>COMPUTATIONAL THINKING</small></div>
    <span class="concept-node node-three">03 <b>实践</b></span>
    <span class="art-dot dot-one"></span><span class="art-dot dot-two"></span>
    <span class="art-caption">从知识到思考，从思考到创造。</span>
  </div>
</template>
